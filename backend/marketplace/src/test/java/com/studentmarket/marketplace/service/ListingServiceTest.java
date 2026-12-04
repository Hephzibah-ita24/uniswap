package com.studentmarket.marketplace.service;

import com.studentmarket.marketplace.dto.CreateListingRequest;
import com.studentmarket.marketplace.dto.ListingResponse;
import com.studentmarket.marketplace.dto.UpdateListingRequest;
import com.studentmarket.marketplace.entity.Category;
import com.studentmarket.marketplace.entity.Faculty;
import com.studentmarket.marketplace.entity.ItemImage;
import com.studentmarket.marketplace.entity.Listing;
import com.studentmarket.marketplace.entity.User;
import com.studentmarket.marketplace.repository.CategoryRepository;
import com.studentmarket.marketplace.repository.FacultyRepository;
import com.studentmarket.marketplace.repository.ListingRepository;
import com.studentmarket.marketplace.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListingServiceTest {

    @Mock private ListingRepository listingRepository;
    @Mock private UserRepository userRepository;
    @Mock private FacultyRepository facultyRepository;
    @Mock private CategoryRepository categoryRepository;

    @InjectMocks private ListingService listingService;

    private User seller;
    private Faculty faculty;
    private Category category;

    @BeforeEach
    void setUp() {
        seller = new User();
        seller.setId(1L);
        seller.setEmail("seller@uni.edu");
        seller.setFullName("Sam Seller");

        faculty = new Faculty();
        faculty.setId(10L);
        faculty.setName("Engineering");

        category = new Category();
        category.setId(20L);
        category.setName("Textbooks");
    }

    // ---------- helper ----------
    private Listing buildListing(Long id, String title, String status) {
        Listing l = new Listing();
        ReflectionTestUtils.setField(l, "id", id); // Listing has no setId()
        l.setSeller(seller);
        l.setFaculty(faculty);
        l.setCategory(category);
        l.setTitle(title);
        l.setDescription("desc");
        l.setPrice(new BigDecimal("25.00"));
        l.setItemCondition("GOOD");
        l.setStatus(status);
        return l;
    }

    // ---------- getById ----------
    @Test
    void getById_existingListing_returnsResponse() {
        when(listingRepository.findById(1L))
                .thenReturn(Optional.of(buildListing(1L, "Calculus book", "AVAILABLE")));

        ListingResponse result = listingService.getById(1L);

        assertEquals("Calculus book", result.title());
        verify(listingRepository).findById(1L);
    }

    @Test
    void getById_missingListing_throwsNotFound() {
        when(listingRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.getById(99L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void getById_usesFirstImageWhenNoPrimary() {
        Listing l = buildListing(1L, "Laptop", "AVAILABLE");
        ItemImage img = new ItemImage();
        img.setImageUrl("http://img/1.png");
        img.setPrimary(false);
        l.getImages().add(img);
        when(listingRepository.findById(1L)).thenReturn(Optional.of(l));

        ListingResponse result = listingService.getById(1L);

        assertEquals(List.of("http://img/1.png"), result.imageUrls());
    }

    // ---------- create ----------
    @Test
    void create_validRequest_savesAvailableListingWithPrimaryImage() {
        CreateListingRequest req = new CreateListingRequest(
                "Calculus book", "Barely used", new BigDecimal("25.00"),
                10L, 20L, "GOOD",
                List.of("https://img/1.png", "https://img/2.png"));

        when(userRepository.findByEmail("seller@uni.edu")).thenReturn(Optional.of(seller));
        when(facultyRepository.findById(10L)).thenReturn(Optional.of(faculty));
        when(categoryRepository.findById(20L)).thenReturn(Optional.of(category));
        when(listingRepository.save(any(Listing.class))).thenAnswer(inv -> inv.getArgument(0));

        listingService.create("seller@uni.edu", req);

        ArgumentCaptor<Listing> captor = ArgumentCaptor.forClass(Listing.class);
        verify(listingRepository).save(captor.capture());
        Listing saved = captor.getValue();

        assertEquals("AVAILABLE", saved.getStatus());
        assertEquals("Calculus book", saved.getTitle());
        assertSame(seller, saved.getSeller());
        assertEquals(2, saved.getImages().size());
        assertTrue(saved.getImages().get(0).getPrimary());
        assertFalse(saved.getImages().get(1).getPrimary());
    }

    @Test
    void create_unknownUser_throwsUnauthorized() {
        CreateListingRequest req = new CreateListingRequest(
                "Book", "d", BigDecimal.TEN, 10L, null, "NEW", null);
        when(userRepository.findByEmail("ghost@uni.edu")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.create("ghost@uni.edu", req));

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
        verify(listingRepository, never()).save(any(Listing.class));
    }

    @Test
    void create_invalidFaculty_throwsBadRequest() {
        CreateListingRequest req = new CreateListingRequest(
                "Book", "d", BigDecimal.TEN, 999L, null, "NEW", null);
        when(userRepository.findByEmail("seller@uni.edu")).thenReturn(Optional.of(seller));
        when(facultyRepository.findById(999L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.create("seller@uni.edu", req));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(listingRepository, never()).save(any(Listing.class));
    }

    @Test
    void create_invalidCategory_throwsBadRequest() {
        CreateListingRequest req = new CreateListingRequest(
                "Book", "d", BigDecimal.TEN, 10L, 999L, "NEW", null);
        when(userRepository.findByEmail("seller@uni.edu")).thenReturn(Optional.of(seller));
        when(facultyRepository.findById(10L)).thenReturn(Optional.of(faculty));
        when(categoryRepository.findById(999L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.create("seller@uni.edu", req));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    // ---------- update ----------
    @Test
    void update_bySeller_updatesFields() {
        Listing existing = buildListing(1L, "Old title", "AVAILABLE");
        when(listingRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(listingRepository.save(any(Listing.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateListingRequest req = new UpdateListingRequest(
                "New title", "New desc", new BigDecimal("30.00"), null, "USED", "SOLD");

        listingService.update("seller@uni.edu", 1L, req);

        assertEquals("New title", existing.getTitle());
        assertEquals(new BigDecimal("30.00"), existing.getPrice());
        assertEquals("SOLD", existing.getStatus());
    }

    @Test
    void update_byAnotherUser_throwsForbidden() {
        when(listingRepository.findById(1L))
                .thenReturn(Optional.of(buildListing(1L, "Title", "AVAILABLE")));
        UpdateListingRequest req = new UpdateListingRequest(
                "Hacked", "d", BigDecimal.ONE, null, "NEW", null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.update("intruder@uni.edu", 1L, req));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(listingRepository, never()).save(any(Listing.class));
    }

    @Test
    void update_missingListing_throwsNotFound() {
        when(listingRepository.findById(5L)).thenReturn(Optional.empty());
        UpdateListingRequest req = new UpdateListingRequest(
                "T", "d", BigDecimal.ONE, null, "NEW", null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.update("seller@uni.edu", 5L, req));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    // ---------- delete ----------
    @Test
    void delete_bySeller_deletesListing() {
        Listing existing = buildListing(1L, "Title", "AVAILABLE");
        when(listingRepository.findById(1L)).thenReturn(Optional.of(existing));

        listingService.delete("seller@uni.edu", 1L);

        verify(listingRepository).delete(existing);
    }

    @Test
    void delete_byAnotherUser_throwsForbidden() {
        when(listingRepository.findById(1L))
                .thenReturn(Optional.of(buildListing(1L, "Title", "AVAILABLE")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.delete("intruder@uni.edu", 1L));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(listingRepository, never()).delete(any(Listing.class));
    }

    // ---------- mine ----------
    @Test
    void mine_returnsSellerListings() {
        when(listingRepository.findBySellerEmailOrderByIdDesc("seller@uni.edu"))
                .thenReturn(List.of(buildListing(2L, "B", "SOLD"), buildListing(1L, "A", "AVAILABLE")));

        List<ListingResponse> result = listingService.mine("seller@uni.edu");

        assertEquals(2, result.size());
    }

    // ---------- search ----------
    @Test
    @SuppressWarnings("unchecked")
    void search_priceAsc_sortsByPriceAscending() {
        when(listingRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(buildListing(1L, "A", "AVAILABLE")));

        List<ListingResponse> result = listingService.search(
                null, null, null, null, null, "price_asc", null);

        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(listingRepository).findAll(any(Specification.class), sortCaptor.capture());
        assertTrue(sortCaptor.getValue().getOrderFor("price").isAscending());
        assertEquals(1, result.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void search_defaultSort_isMostRecentFirst() {
        when(listingRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of());

        listingService.search(10L, 20L, "good", BigDecimal.ONE, BigDecimal.TEN, null, "calculus book");

        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(listingRepository).findAll(any(Specification.class), sortCaptor.capture());
        assertTrue(sortCaptor.getValue().getOrderFor("createdAt").isDescending());
    }

    // ---------- similar ----------
    @Test
    @SuppressWarnings("unchecked")
    void similar_returnsAtMostEightListings() {
        Listing base = buildListing(1L, "Base", "AVAILABLE");
        when(listingRepository.findById(1L)).thenReturn(Optional.of(base));
        when(listingRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(buildListing(2L, "Other", "AVAILABLE"))));

        List<ListingResponse> result = listingService.similar(1L);

        ArgumentCaptor<Pageable> pageCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(listingRepository).findAll(any(Specification.class), pageCaptor.capture());
        assertEquals(8, pageCaptor.getValue().getPageSize());
        assertEquals(1, result.size());
    }

    @Test
    void similar_missingBase_throwsNotFound() {
        when(listingRepository.findById(404L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> listingService.similar(404L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}