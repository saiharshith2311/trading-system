package com.trading.platform.service;

import com.trading.platform.dto.market.StockPrice;
import com.trading.platform.dto.portfolio.PortfolioPnLResponse;
import com.trading.platform.entity.Portfolio;
import com.trading.platform.entity.Position;
import com.trading.platform.entity.User;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.PositionRepository;
import com.trading.platform.exception.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PortfolioService {
    private final PortfolioRepository portfolioRepository;
    private final PositionRepository positionRepository;
    private final YahooFinanceService yahooFinanceService;

    @Value("${trading.initial-balance:100000.00}")
    private BigDecimal initialBalance;


    @Cacheable(value = "portfolio",key = "#user.id")
    @Transactional(readOnly = true)
    public Portfolio getPortfolioByUser(User user) {
        return portfolioRepository.findByUser(user).orElseThrow(() -> new PortfolioNotFoundException("Portfolio not found"));
    }

    public BigDecimal getTotalValue(Portfolio portfolio) {
        return portfolio.getCashBalance();
    }


    @CacheEvict(value = "portfolio", key = "#user.id")
    public void updateCashBalance(Portfolio portfolio, BigDecimal cashBalance) {
        portfolio.setCashBalance(portfolio.getCashBalance().add(cashBalance));
    }

    /**
     * Deposit shares into user's portfolio (for testing/admin purposes)
     * This simulates receiving shares from an IPO or transfer
     */
    @Transactional
    public Position depositShares(User user, String symbol, int quantity, BigDecimal averageCost) {
        Portfolio portfolio = getPortfolioByUser(user);
        String upperSymbol = symbol.toUpperCase();

        // Check if user already has a position in this stock
        Position position = positionRepository.findByPortfolioAndSymbol(portfolio, upperSymbol)
                .orElse(null);

        if (position == null) {
            // Create new position
            position = Position.builder()
                    .portfolio(portfolio)
                    .symbol(upperSymbol)
                    .quantity(quantity)
                    .averageCost(averageCost)
                    .createdAt(java.time.Instant.now())
                    .build();
            log.info("Created new position: {} shares of {} for user {}",
                    quantity, upperSymbol, user.getEmail());
        } else {
            // Update existing position
            int newQuantity = position.getQuantity() + quantity;
            BigDecimal totalCost = position.getAverageCost()
                    .multiply(BigDecimal.valueOf(position.getQuantity()))
                    .add(averageCost.multiply(BigDecimal.valueOf(quantity)));
            BigDecimal newAverageCost = totalCost.divide(BigDecimal.valueOf(newQuantity), 2,
                    java.math.RoundingMode.HALF_UP);

            position.setQuantity(newQuantity);
            position.setAverageCost(newAverageCost);
            log.info("Updated position: {} shares of {} for user {}",
                    newQuantity, upperSymbol, user.getEmail());
        }

        return positionRepository.save(position);
    }

    @CacheEvict(value = "portfolio", key = "#user.id")
    public void evictPortfolioCache(User user) {
        log.debug("Evicted portfolio cache for user {}", user.getEmail());
    }

    @Transactional(readOnly = true)
    public PortfolioPnLResponse calculatePnL(User user) {
        Portfolio portfolio = getPortfolioByUser(user);
        List<Position> positions = positionRepository.findByPortfolio(portfolio);

        BigDecimal positionsMarketValue = BigDecimal.ZERO;
        BigDecimal totalCostBasis = BigDecimal.ZERO;
        List<PortfolioPnLResponse.PositionPnL> positionPnLs = new ArrayList<>();

        for (Position position : positions) {
            StockPrice stockPrice = yahooFinanceService.getStockPrice(position.getSymbol());
            BigDecimal currentPrice = BigDecimal.valueOf(stockPrice.getPrice());
            BigDecimal marketValue = currentPrice.multiply(BigDecimal.valueOf(position.getQuantity()));
            BigDecimal costBasis = position.getAverageCost().multiply(BigDecimal.valueOf(position.getQuantity()));
            BigDecimal unrealizedPnL = marketValue.subtract(costBasis);
            BigDecimal unrealizedPnLPercent = costBasis.compareTo(BigDecimal.ZERO) > 0
                    ? unrealizedPnL.multiply(BigDecimal.valueOf(100)).divide(costBasis, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            positionsMarketValue = positionsMarketValue.add(marketValue);
            totalCostBasis = totalCostBasis.add(costBasis);

            positionPnLs.add(PortfolioPnLResponse.PositionPnL.builder()
                    .symbol(position.getSymbol())
                    .quantity(position.getQuantity())
                    .averageCost(position.getAverageCost())
                    .currentPrice(currentPrice)
                    .marketValue(marketValue.setScale(2, RoundingMode.HALF_UP))
                    .unrealizedPnL(unrealizedPnL.setScale(2, RoundingMode.HALF_UP))
                    .unrealizedPnLPercent(unrealizedPnLPercent)
                    .build());
        }

        BigDecimal totalPortfolioValue = portfolio.getCashBalance().add(positionsMarketValue);
        BigDecimal unrealizedPnL = positionsMarketValue.subtract(totalCostBasis);
        BigDecimal totalPnL = totalPortfolioValue.subtract(initialBalance);

        return PortfolioPnLResponse.builder()
                .cashBalance(portfolio.getCashBalance())
                .positionsMarketValue(positionsMarketValue.setScale(2, RoundingMode.HALF_UP))
                .totalPortfolioValue(totalPortfolioValue.setScale(2, RoundingMode.HALF_UP))
                .unrealizedPnL(unrealizedPnL.setScale(2, RoundingMode.HALF_UP))
                .initialBalance(initialBalance)
                .totalPnL(totalPnL.setScale(2, RoundingMode.HALF_UP))
                .positions(positionPnLs)
                .build();
    }
}
