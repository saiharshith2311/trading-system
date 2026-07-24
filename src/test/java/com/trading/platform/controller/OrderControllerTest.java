package com.trading.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trading.platform.dto.order.OrderRequest;
import com.trading.platform.dto.order.OrderResponse;
import com.trading.platform.entity.*;
import com.trading.platform.security.JwtService;
import com.trading.platform.service.OrderService;
import com.trading.platform.service.UserService;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for OrderController using MockMvc.
 * Tests HTTP layer: request parsing, response codes, JSON structure.
 */
@WebMvcTest(OrderController.class)
@DisplayName("Order Controller Tests")
public class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private RateLimiterRegistry rateLimiterRegistry;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("test@example.com");
        testUser.setRole(UserRole.CUSTOMER);

        when(userService.findByEmail(any())).thenReturn(testUser);

        RateLimiter defaultLimiter = RateLimiter.ofDefaults("orderApiTest");
        when(rateLimiterRegistry.rateLimiter(any(String.class))).thenReturn(defaultLimiter);
    }

    @Test
    @WithMockUser(username = "test@example.com")
    @DisplayName("POST /orders — returns 201 CREATED with order response")
    void testPlaceOrder() throws Exception {
        OrderRequest request = new OrderRequest();
        request.setSymbol("RELIANCE");
        request.setSide(OrderSide.BUY);
        request.setOrderType(OrderType.LIMIT);
        request.setQuantity(10);
        request.setPrice(new BigDecimal("2500.00"));

        OrderResponse response = OrderResponse.builder()
                .id(1L)
                .symbol("RELIANCE")
                .side(OrderSide.BUY)
                .quantity(10)
                .price(new BigDecimal("2500.00"))
                .status(OrderStatus.PENDING)
                .filledQuantity(0)
                .build();

        when(orderService.placeOrder(any(OrderRequest.class), any(User.class))).thenReturn(response);

        mockMvc.perform(post("/orders")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.symbol").value("RELIANCE"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @WithMockUser(username = "test@example.com")
    @DisplayName("GET /orders — returns 200 with list of orders")
    void testGetUserOrders() throws Exception {
        OrderResponse order = OrderResponse.builder()
                .id(1L)
                .symbol("RELIANCE")
                .side(OrderSide.BUY)
                .quantity(10)
                .status(OrderStatus.FILLED)
                .build();

        when(orderService.getAllOrders(any(User.class))).thenReturn(List.of(order));

        mockMvc.perform(get("/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].symbol").value("RELIANCE"))
                .andExpect(jsonPath("$[0].status").value("FILLED"));
    }

    @Test
    @DisplayName("GET /orders — returns 401 without authentication")
    void testUnauthorizedAccess() throws Exception {
        mockMvc.perform(get("/orders"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "test@example.com")
    @DisplayName("DELETE /orders/{id} — cancels order and returns 200")
    void testCancelOrder() throws Exception {
        OrderResponse response = OrderResponse.builder()
                .id(1L)
                .symbol("RELIANCE")
                .status(OrderStatus.CANCELLED)
                .build();

        when(orderService.cancelOrder(any(Long.class), any(User.class))).thenReturn(response);

        mockMvc.perform(delete("/orders/1").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }
}
