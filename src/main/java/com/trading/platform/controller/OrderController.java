package com.trading.platform.controller;


import com.trading.platform.dto.order.OrderRequest;
import com.trading.platform.dto.order.OrderResponse;
import com.trading.platform.entity.User;
import com.trading.platform.security.SecurityUtils;
import com.trading.platform.service.OrderService;
import com.trading.platform.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/orders")
public class OrderController {
    private final OrderService orderService;
    private final UserService userService;

    private User getCurrentUser() {
        String email= SecurityUtils.getCurrentUserEmail()   ;
        return userService.findByEmail(email);
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(@Valid @RequestBody  OrderRequest orderRequest) {
        User user=getCurrentUser();
        OrderResponse orderResponse=orderService.placeOrder(orderRequest,user);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderResponse);
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> getUserOrders() {
        User user=getCurrentUser();
        List<OrderResponse> orders=orderService.getAllOrders(user);
        return ResponseEntity.ok(orders);

    }
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable Long id) {
        User user=getCurrentUser();
        OrderResponse orderResponse=orderService.getOrder(id,user);
        return ResponseEntity.ok(orderResponse);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<OrderResponse> deleteOrder(@PathVariable Long id) {
        User user=getCurrentUser();
        OrderResponse orderResponse=orderService.cancelOrder(id,user);
        return ResponseEntity.ok(orderResponse);
    }

}
