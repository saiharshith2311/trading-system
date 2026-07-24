package com.trading.platform.controller;

import com.trading.platform.dto.portfolio.PortfolioPnLResponse;
import com.trading.platform.dto.portfolio.PortfolioResponse;
import com.trading.platform.entity.Portfolio;
import com.trading.platform.entity.Position;
import com.trading.platform.entity.User;
import com.trading.platform.security.SecurityUtils;
import com.trading.platform.service.PortfolioService;
import com.trading.platform.service.UserService;
import com.trading.platform.repository.PositionRepository;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@RestController
@RequestMapping("/portfolio")
public class PortfolioController {
    private final PortfolioService portfolioService;
    private final UserService userService;
    private final PositionRepository positionRepository;

    private User getCurrentUser() {
        String email = SecurityUtils.getCurrentUserEmail();
        return userService.findByEmail(email);
    }

    @GetMapping

    public ResponseEntity<PortfolioResponse> getPortfolio() {
        User user = getCurrentUser();
        Portfolio portfolio = portfolioService.getPortfolioByUser(user);

        PortfolioResponse portfolioResponse = PortfolioResponse.builder()
                .id(portfolio.getId())
                .cashBalance(portfolio.getCashBalance())
                .build();
        return ResponseEntity.ok(portfolioResponse);
    }

    @GetMapping("/positions")
    public ResponseEntity<List<Map<String, Object>>> getPositions() {
        User user = getCurrentUser();
        Portfolio portfolio = portfolioService.getPortfolioByUser(user);
        List<Position> positions = positionRepository.findByPortfolio(portfolio);

        List<Map<String, Object>> positionData = positions.stream()
                .map(p -> Map.<String, Object>of(
                        "symbol", p.getSymbol(),
                        "quantity", p.getQuantity(),
                        "averageCost", p.getAverageCost()))
                .collect(Collectors.toList());

        return ResponseEntity.ok(positionData);
    }

    @GetMapping("/pnl")
    public ResponseEntity<PortfolioPnLResponse> getPortfolioPnL() {
        User user = getCurrentUser();
        return ResponseEntity.ok(portfolioService.calculatePnL(user));
    }
}
