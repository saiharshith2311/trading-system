package com.trading.platform.service;

import com.trading.platform.entity.*;
import com.trading.platform.exception.PortfolioNotFoundException;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.PositionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class TradeSettlementService {

    private final PortfolioRepository portfolioRepository;
    private final PositionRepository positionRepository;
    private final PortfolioService portfolioService;

    @Transactional
    public void settleTrade(Trade trade) {
        BigDecimal tradeValue = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));

        User buyer = trade.getBuyOrder().getUser();
        User seller = trade.getSellOrder().getUser();

        log.info("Settling trade: {} shares of {} @ {} (total: {})",
                trade.getQuantity(), trade.getSymbol(), trade.getPrice(), tradeValue);

        if (buyer != null) {
            settleBuyer(buyer, trade.getSymbol(), trade.getQuantity(), trade.getPrice(), tradeValue);
            portfolioService.evictPortfolioCache(buyer);
        }

        if (seller != null) {
            settleSeller(seller, trade.getSymbol(), trade.getQuantity(), tradeValue);
            portfolioService.evictPortfolioCache(seller);
        }

        log.info("Trade settled successfully for {} shares of {}", trade.getQuantity(), trade.getSymbol());
    }

    private void settleBuyer(User buyer, String symbol, int quantity, BigDecimal price, BigDecimal tradeValue) {
        Portfolio buyerPortfolio = portfolioRepository.findByUser(buyer)
                .orElseThrow(() -> new PortfolioNotFoundException("Buyer portfolio not found"));

        buyerPortfolio.setCashBalance(buyerPortfolio.getCashBalance().subtract(tradeValue));
        buyerPortfolio.setUpdatedAt(Instant.now());
        portfolioRepository.save(buyerPortfolio);

        Position position = positionRepository.findByPortfolioAndSymbol(buyerPortfolio, symbol.toUpperCase())
                .orElse(null);

        if (position == null) {
            position = Position.builder()
                    .portfolio(buyerPortfolio)
                    .symbol(symbol.toUpperCase())
                    .quantity(quantity)
                    .averageCost(price)
                    .createdAt(Instant.now())
                    .build();
        } else {
            int newQuantity = position.getQuantity() + quantity;
            BigDecimal totalCost = position.getAverageCost()
                    .multiply(BigDecimal.valueOf(position.getQuantity()))
                    .add(price.multiply(BigDecimal.valueOf(quantity)));
            BigDecimal newAvgCost = totalCost.divide(BigDecimal.valueOf(newQuantity), 4, RoundingMode.HALF_UP);

            position.setQuantity(newQuantity);
            position.setAverageCost(newAvgCost);
            position.setUpdatedAt(Instant.now());
        }
        positionRepository.save(position);

        log.info("Buyer {} settled: -₹{} cash, +{} shares of {}",
                buyer.getEmail(), tradeValue, quantity, symbol);
    }

    private void settleSeller(User seller, String symbol, int quantity, BigDecimal tradeValue) {
        Portfolio sellerPortfolio = portfolioRepository.findByUser(seller)
                .orElseThrow(() -> new PortfolioNotFoundException("Seller portfolio not found"));

        sellerPortfolio.setCashBalance(sellerPortfolio.getCashBalance().add(tradeValue));
        sellerPortfolio.setUpdatedAt(Instant.now());
        portfolioRepository.save(sellerPortfolio);

        Position position = positionRepository.findByPortfolioAndSymbol(sellerPortfolio, symbol.toUpperCase())
                .orElseThrow(() -> new PortfolioNotFoundException("Seller position not found for " + symbol));

        int newQuantity = position.getQuantity() - quantity;
        if (newQuantity <= 0) {
            positionRepository.delete(position);
            log.info("Seller {} position removed: sold all {} shares", seller.getEmail(), symbol);
        } else {
            position.setQuantity(newQuantity);
            position.setUpdatedAt(Instant.now());
            positionRepository.save(position);
        }

        log.info("Seller {} settled: +₹{} cash, -{} shares of {}",
                seller.getEmail(), tradeValue, quantity, symbol);
    }
}
