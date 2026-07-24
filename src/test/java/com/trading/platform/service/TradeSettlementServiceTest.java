package com.trading.platform.service;

import com.trading.platform.entity.*;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.PositionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for TradeSettlementService.
 * Verifies cash balance updates and position changes after trade execution.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Trade Settlement Service Tests")
public class TradeSettlementServiceTest {

    @Mock
    private PortfolioRepository portfolioRepository;

    @Mock
    private PositionRepository positionRepository;

    @Mock
    private PortfolioService portfolioService;

    @InjectMocks
    private TradeSettlementService tradeSettlementService;

    // ─────────────────────────────────────────────────────────────────────────
    // BUYER CASH DEDUCTION
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Buyer cash deducted correctly: 10 shares @ ₹500 = ₹5000 deducted")
    void testBuyerCashDeduction() {
        // Setup
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 100, new BigDecimal("400.00"));
        Trade trade = createTrade(buyer, seller, "RELIANCE", 10, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE")).thenReturn(Optional.empty());
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        // Execute
        tradeSettlementService.settleTrade(trade);

        // Verify buyer cash: 100000 - (10 * 500) = 95000
        assertEquals(new BigDecimal("95000.00"), buyerPortfolio.getCashBalance());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SELLER CASH CREDIT
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Seller cash credited correctly: 10 shares @ ₹500 = ₹5000 credited")
    void testSellerCashCredit() {
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 100, new BigDecimal("400.00"));
        Trade trade = createTrade(buyer, seller, "RELIANCE", 10, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE")).thenReturn(Optional.empty());
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        tradeSettlementService.settleTrade(trade);

        // Verify seller cash: 100000 + (10 * 500) = 105000
        assertEquals(new BigDecimal("105000.00"), sellerPortfolio.getCashBalance());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // BUYER POSITION CREATION (First-time purchase)
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("New position created for buyer's first purchase of a stock")
    void testBuyerNewPositionCreated() {
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 100, new BigDecimal("400.00"));
        Trade trade = createTrade(buyer, seller, "RELIANCE", 10, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE")).thenReturn(Optional.empty());
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        tradeSettlementService.settleTrade(trade);

        // Verify position was saved
        ArgumentCaptor<Position> captor = ArgumentCaptor.forClass(Position.class);
        verify(positionRepository, atLeastOnce()).save(captor.capture());

        // Find the buyer's saved position
        Position savedPosition = captor.getAllValues().stream()
                .filter(p -> p.getPortfolio().equals(buyerPortfolio))
                .findFirst()
                .orElseThrow();

        assertEquals("RELIANCE", savedPosition.getSymbol());
        assertEquals(10, savedPosition.getQuantity());
        assertEquals(new BigDecimal("500.00"), savedPosition.getAverageCost());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SELLER POSITION REDUCED
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Seller position reduced after selling some shares")
    void testSellerPositionReduced() {
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 100, new BigDecimal("400.00"));
        Trade trade = createTrade(buyer, seller, "RELIANCE", 30, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE")).thenReturn(Optional.empty());
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        tradeSettlementService.settleTrade(trade);

        // Seller had 100, sold 30, should have 70
        assertEquals(70, sellerPosition.getQuantity());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // SELLER POSITION REMOVED WHEN FULLY SOLD
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Seller position deleted when all shares are sold")
    void testSellerPositionRemovedWhenFullySold() {
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 50, new BigDecimal("400.00"));
        Trade trade = createTrade(buyer, seller, "RELIANCE", 50, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE")).thenReturn(Optional.empty());
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        tradeSettlementService.settleTrade(trade);

        // Position should be deleted, not just set to 0
        verify(positionRepository).delete(sellerPosition);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // WEIGHTED AVERAGE COST UPDATE
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Buyer's average cost recalculated when buying more of existing stock")
    void testWeightedAverageCostUpdate() {
        User buyer = createUser(1L, "buyer@test.com");
        User seller = createUser(2L, "seller@test.com");
        Portfolio buyerPortfolio = createPortfolio(buyer, new BigDecimal("100000.00"));
        Portfolio sellerPortfolio = createPortfolio(seller, new BigDecimal("100000.00"));
        // Buyer already owns 10 shares at ₹400 avg cost
        Position buyerExistingPosition = createPosition(buyerPortfolio, "RELIANCE", 10, new BigDecimal("400.00"));
        Position sellerPosition = createPosition(sellerPortfolio, "RELIANCE", 100, new BigDecimal("300.00"));
        // Buying 10 more at ₹500
        Trade trade = createTrade(buyer, seller, "RELIANCE", 10, new BigDecimal("500.00"));

        when(portfolioRepository.findByUser(buyer)).thenReturn(Optional.of(buyerPortfolio));
        when(portfolioRepository.findByUser(seller)).thenReturn(Optional.of(sellerPortfolio));
        when(positionRepository.findByPortfolioAndSymbol(buyerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(buyerExistingPosition));
        when(positionRepository.findByPortfolioAndSymbol(sellerPortfolio, "RELIANCE"))
                .thenReturn(Optional.of(sellerPosition));

        tradeSettlementService.settleTrade(trade);

        // New avg = (400*10 + 500*10) / 20 = 9000/20 = 450
        assertEquals(20, buyerExistingPosition.getQuantity());
        assertEquals(new BigDecimal("450.0000"), buyerExistingPosition.getAverageCost());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPER METHODS
    // ─────────────────────────────────────────────────────────────────────────

    private User createUser(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        return user;
    }

    private Portfolio createPortfolio(User user, BigDecimal cashBalance) {
        Portfolio portfolio = new Portfolio();
        portfolio.setId(user.getId());
        portfolio.setUser(user);
        portfolio.setCashBalance(cashBalance);
        portfolio.setCreatedAt(Instant.now());
        return portfolio;
    }

    private Position createPosition(Portfolio portfolio, String symbol, int quantity, BigDecimal avgCost) {
        return Position.builder()
                .id(1L)
                .portfolio(portfolio)
                .symbol(symbol)
                .quantity(quantity)
                .averageCost(avgCost)
                .createdAt(Instant.now())
                .build();
    }

    private Trade createTrade(User buyer, User seller, String symbol, int quantity, BigDecimal price) {
        Order buyOrder = Order.builder().id(1L).user(buyer).symbol(symbol)
                .side(OrderSide.BUY).quantity(quantity).price(price)
                .status(OrderStatus.FILLED).filledQuantity(quantity).build();
        Order sellOrder = Order.builder().id(2L).user(seller).symbol(symbol)
                .side(OrderSide.SELL).quantity(quantity).price(price)
                .status(OrderStatus.FILLED).filledQuantity(quantity).build();

        return Trade.builder()
                .id(1L)
                .buyOrder(buyOrder)
                .sellOrder(sellOrder)
                .symbol(symbol)
                .quantity(quantity)
                .price(price)
                .executedAt(Instant.now())
                .build();
    }
}
