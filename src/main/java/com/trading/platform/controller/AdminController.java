package com.trading.platform.controller;

import com.trading.platform.dto.portfolio.PositionResponse;
import com.trading.platform.entity.Position;
import com.trading.platform.entity.User;
import com.trading.platform.security.SecurityUtils;
import com.trading.platform.service.PortfolioService;
import com.trading.platform.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Admin Controller for testing purposes.
 * In production, these endpoints should be protected with admin-only access.
 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final PortfolioService portfolioService;
    private final UserService userService;

    /**
     * Deposit shares into the current user's portfolio.
     * This is for testing the matching engine.
     * 
     * Example request:
     * POST /api/admin/deposit-shares
     * {
     * "symbol": "RELIANCE",
     * "quantity": 100,
     * "averageCost": 2500.00
     * }
     */
    @PostMapping("/deposit-shares")
    public ResponseEntity<?> depositShares(@RequestBody Map<String, Object> request) {
        String email = SecurityUtils.getCurrentUserEmail();
        User user = userService.findByEmail(email);

        String symbol = (String) request.get("symbol");
        int quantity = (Integer) request.get("quantity");
        BigDecimal averageCost = new BigDecimal(request.get("averageCost").toString());

        log.info("Admin: Depositing {} shares of {} for user {}", quantity, symbol, email);

        Position position = portfolioService.depositShares(user, symbol, quantity, averageCost);

        PositionResponse response = PositionResponse.builder()
                .symbol(position.getSymbol())
                .quantity(position.getQuantity())
                .averageCost(position.getAverageCost())
                .build();

        return ResponseEntity.ok(Map.of(
                "message", "Shares deposited successfully",
                "position", response));
    }
}
