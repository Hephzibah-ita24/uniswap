package com.studentmarket.marketplace.controller;

import com.studentmarket.marketplace.dto.ListingResponse;
import com.studentmarket.marketplace.entity.User;
import com.studentmarket.marketplace.security.JwtAuthFilter;
import com.studentmarket.marketplace.security.SecurityConfig;
import com.studentmarket.marketplace.service.ListingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Real SecurityConfig / JwtAuthFilter are excluded: this class tests the controller only.
// Authentication is simulated with a User principal (what @AuthenticationPrincipal injects).
@WebMvcTest(
        controllers = ListingController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {SecurityConfig.class, JwtAuthFilter.class}))
class ListingControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ListingService listingService;

    private RequestPostProcessor loggedIn;
    private ListingResponse sample;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1L);
        user.setEmail("seller@uni.edu");
        loggedIn = authentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));

        sample = new ListingResponse(
                1L, "Calculus book", "desc", new BigDecimal("25.00"),
                "AVAILABLE", "GOOD",
                10L, "Engineering", 20L, "Textbooks",
                1L, "Sam Seller",
                null, List.of(), null);
    }

    @Test
    void search_returnsListingsAsJson() throws Exception {
        when(listingService.search(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(sample));

        mockMvc.perform(get("/api/listings").param("q", "calculus").with(loggedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Calculus book"))
                .andExpect(jsonPath("$[0].price").value(25.00));
    }

    @Test
    void getById_existing_returns200() throws Exception {
        when(listingService.getById(1L)).thenReturn(sample);

        mockMvc.perform(get("/api/listings/1").with(loggedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.facultyName").value("Engineering"));
    }

    @Test
    void getById_missing_returns404() throws Exception {
        when(listingService.getById(99L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found"));

        mockMvc.perform(get("/api/listings/99").with(loggedIn))
                .andExpect(status().isNotFound());
    }

    @Test
    void mine_usesLoggedInUsersEmail() throws Exception {
        when(listingService.mine("seller@uni.edu")).thenReturn(List.of(sample));

        mockMvc.perform(get("/api/listings/mine").with(loggedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void create_validBody_returns201() throws Exception {
        when(listingService.create(eq("seller@uni.edu"), any())).thenReturn(sample);

        String body = """
                {"title":"Calculus book","description":"desc","price":25.00,
                 "facultyId":10,"categoryId":20,"itemCondition":"GOOD",
                 "imageUrls":["https://img/1.png"]}""";

        mockMvc.perform(post("/api/listings").with(loggedIn).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Calculus book"));
    }

    @Test
    void create_blankTitle_returns400() throws Exception {
        String body = """
                {"title":"","price":25.00,"facultyId":10,"itemCondition":"GOOD"}""";

        mockMvc.perform(post("/api/listings").with(loggedIn).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_invalidCondition_returns400() throws Exception {
        String body = """
                {"title":"Book","price":25.00,"facultyId":10,"itemCondition":"BROKEN"}""";

        mockMvc.perform(post("/api/listings").with(loggedIn).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void update_notOwner_returns403() throws Exception {
        when(listingService.update(eq("seller@uni.edu"), eq(1L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your listing"));

        String body = """
                {"title":"New","price":10.00,"itemCondition":"USED"}""";

        mockMvc.perform(put("/api/listings/1").with(loggedIn).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void delete_owner_returns204() throws Exception {
        mockMvc.perform(delete("/api/listings/1").with(loggedIn).with(csrf()))
                .andExpect(status().isNoContent());

        verify(listingService).delete("seller@uni.edu", 1L);
    }
}