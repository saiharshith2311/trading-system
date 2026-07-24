package com.trading.platform;

import com.trading.platform.dto.auth.RegisterRequest;
import com.trading.platform.dto.order.OrderRequest;
import com.trading.platform.dto.portfolio.PortfolioPnLResponse;
import com.trading.platform.dto.trade.TradeResponse;
import com.trading.platform.entity.*;
import com.trading.platform.exception.EmailAlreadyRegisteredException;
import com.trading.platform.exception.InvalidOrderException;
import com.trading.platform.repository.TradeRepository;
import com.trading.platform.service.OrderService;
import com.trading.platform.service.PortfolioService;
import com.trading.platform.service.TradeService;
import com.trading.platform.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Trading Platform Integration Tests")
class TradingFlowIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private PortfolioService portfolioService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private TradeService tradeService;

    @Autowired
    private TradeRepository tradeRepository;

    @Test
    @DisplayName("Register → deposit shares → sell → buy → trade executed → portfolio updated")
    void fullTradingFlow() {
        User seller = register("seller-flow@test.com", "Seller", "User");
        User buyer = register("buyer-flow@test.com", "Buyer", "User");

        portfolioService.depositShares(seller, "RELIANCE", 50, new BigDecimal("2500.00"));

        orderService.placeOrder(limit("RELIANCE", OrderSide.SELL, 10, "2500.00"), seller);

        BigDecimal buyerCashBefore = portfolioService.getPortfolioByUser(buyer).getCashBalance();
        BigDecimal sellerCashBefore = portfolioService.getPortfolioByUser(seller).getCashBalance();

        var buyResponse = orderService.placeOrder(limit("RELIANCE", OrderSide.BUY, 10, "2500.00"), buyer);

        assertEquals(OrderStatus.FILLED, buyResponse.getStatus());
        assertEquals(10, buyResponse.getFilledQuantity());

        List<Trade> trades = tradeRepository.findBySymbolOrderByExecutedAtDesc("RELIANCE");
        assertFalse(trades.isEmpty());
        assertEquals(10, trades.get(0).getQuantity());

        assertEquals(buyerCashBefore.subtract(new BigDecimal("25000.00")),
                portfolioService.getPortfolioByUser(buyer).getCashBalance());
        assertEquals(sellerCashBefore.add(new BigDecimal("25000.00")),
                portfolioService.getPortfolioByUser(seller).getCashBalance());
    }

    @Test
    @DisplayName("Cancel removes resting sell — buy does not match cancelled order")
    void cancelPreventsMatch() {
        User seller = register("cancel-seller@test.com", "Cancel", "Seller");
        User buyer = register("cancel-buyer@test.com", "Cancel", "Buyer");

        portfolioService.depositShares(seller, "TCS", 20, new BigDecimal("3000.00"));

        var sellResponse = orderService.placeOrder(limit("TCS", OrderSide.SELL, 5, "3000.00"), seller);
        assertEquals(OrderStatus.PENDING, sellResponse.getStatus());

        var cancelled = orderService.cancelOrder(sellResponse.getId(), seller);
        assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());

        var buyResponse = orderService.placeOrder(limit("TCS", OrderSide.BUY, 5, "3000.00"), buyer);
        assertEquals(OrderStatus.PENDING, buyResponse.getStatus());
        assertEquals(0, buyResponse.getFilledQuantity());
        assertTrue(tradeRepository.findBySymbolOrderByExecutedAtDesc("TCS").isEmpty());
    }

    @Test
    @DisplayName("Cannot cancel an already filled order")
    void cannotCancelFilledOrder() {
        User seller = register("filled-seller@test.com", "Filled", "Seller");
        User buyer = register("filled-buyer@test.com", "Filled", "Buyer");
        portfolioService.depositShares(seller, "INFY", 10, new BigDecimal("1400.00"));

        orderService.placeOrder(limit("INFY", OrderSide.SELL, 5, "1400.00"), seller);
        var buy = orderService.placeOrder(limit("INFY", OrderSide.BUY, 5, "1400.00"), buyer);
        assertEquals(OrderStatus.FILLED, buy.getStatus());

        assertThrows(InvalidOrderException.class,
                () -> orderService.cancelOrder(buy.getId(), buyer));
    }

    @Test
    @DisplayName("Duplicate email registration is rejected")
    void duplicateRegistrationRejected() {
        register("dup@test.com", "Dup", "One");
        assertThrows(EmailAlreadyRegisteredException.class,
                () -> register("dup@test.com", "Dup", "Two"));
    }

    @Test
    @DisplayName("New user starts with 100000 cash portfolio")
    void newUserGetsInitialBalance() {
        User user = register("balance@test.com", "Bal", "User");
        assertEquals(0, new BigDecimal("100000.00")
                .compareTo(portfolioService.getPortfolioByUser(user).getCashBalance()));
    }

    @Test
    @DisplayName("Trade history API returns trades for buyer after match")
    void tradeHistoryForBuyer() {
        User seller = register("hist-seller@test.com", "Hist", "Seller");
        User buyer = register("hist-buyer@test.com", "Hist", "Buyer");
        portfolioService.depositShares(seller, "SBIN", 30, new BigDecimal("600.00"));

        orderService.placeOrder(limit("SBIN", OrderSide.SELL, 10, "600.00"), seller);
        orderService.placeOrder(limit("SBIN", OrderSide.BUY, 10, "600.00"), buyer);

        List<TradeResponse> buyerTrades = tradeService.getUserTrades(buyer);
        assertFalse(buyerTrades.isEmpty());
        assertEquals("BUY", buyerTrades.get(0).getSide());
        assertEquals("SBIN", buyerTrades.get(0).getSymbol());
        assertEquals(10, buyerTrades.get(0).getQuantity());
    }

    @Test
    @DisplayName("Portfolio P&L returns cash, positions market value, and totals")
    void portfolioPnLAfterBuy() {
        User seller = register("pnl-seller@test.com", "Pnl", "Seller");
        User buyer = register("pnl-buyer@test.com", "Pnl", "Buyer");
        portfolioService.depositShares(seller, "ITC", 100, new BigDecimal("400.00"));

        orderService.placeOrder(limit("ITC", OrderSide.SELL, 20, "400.00"), seller);
        orderService.placeOrder(limit("ITC", OrderSide.BUY, 20, "400.00"), buyer);

        PortfolioPnLResponse pnl = portfolioService.calculatePnL(buyer);
        assertNotNull(pnl.getCashBalance());
        assertNotNull(pnl.getTotalPortfolioValue());
        assertNotNull(pnl.getUnrealizedPnL());
        assertFalse(pnl.getPositions().isEmpty());
        assertEquals("ITC", pnl.getPositions().get(0).getSymbol());
        assertEquals(20, pnl.getPositions().get(0).getQuantity());
    }

    private User register(String email, String first, String last) {
        RegisterRequest request = new RegisterRequest();
        request.setFirstName(first);
        request.setLastName(last);
        request.setEmail(email);
        request.setPassword("password123");
        return userService.register(request);
    }

    private OrderRequest limit(String symbol, OrderSide side, int qty, String price) {
        OrderRequest request = new OrderRequest();
        request.setSymbol(symbol);
        request.setSide(side);
        request.setOrderType(OrderType.LIMIT);
        request.setQuantity(qty);
        request.setPrice(new BigDecimal(price));
        return request;
    }
}
