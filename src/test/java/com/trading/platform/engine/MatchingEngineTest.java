package com.trading.platform.engine;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.entity.User;
import com.trading.platform.event.OrderEventProducer;
import com.trading.platform.repository.OrderRepository;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.TradeRepository;
import com.trading.platform.service.TradeSettlementService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the MatchingEngine.
 * Uses Mockito to mock repositories — tests matching logic in isolation.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Matching Engine Tests")
public class MatchingEngineTest {

        @Mock
        private OrderRepository orderRepository;

        @Mock
        private TradeRepository tradeRepository;

        @Mock
        private TradeSettlementService tradeSettlementService;

        @Mock
        private OrderEventProducer orderEventProducer;

        @Mock
        private PortfolioRepository portfolioRepository;

        @InjectMocks
        private MatchingEngine matchingEngine;

        @org.junit.jupiter.api.BeforeEach
        void setUp() {
                org.mockito.Mockito.when(orderRepository.findByStatusIn(org.mockito.ArgumentMatchers.anyList()))
                                .thenReturn(java.util.Collections.emptyList());
                matchingEngine.rebuildOrderBooks();
        }

        // ─────────────────────────────────────────────────────────────────────────
        // EXACT MATCH TESTS
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("Exact match — same price, same quantity → both FILLED")
        void testExactMatch() {
                Order buyOrder = buildOrder(1L, OrderSide.BUY, "RELIANCE", 100, "500.00");
                Order sellOrder = buildOrder(2L, OrderSide.SELL, "RELIANCE", 100, "500.00");

                matchingEngine.submitOrder(sellOrder);
                matchingEngine.submitOrder(buyOrder);

                assertEquals(OrderStatus.FILLED, buyOrder.getStatus(), "Buy order should be FILLED");
                assertEquals(OrderStatus.FILLED, sellOrder.getStatus(), "Sell order should be FILLED");
                assertEquals(100, buyOrder.getFilledQuantity());
                assertEquals(100, sellOrder.getFilledQuantity());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // PARTIAL FILL TESTS
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("Partial fill — buy 100, sell 40 → buyer partially filled, seller fully filled")
        void testPartialFill() {
                Order buyOrder = buildOrder(1L, OrderSide.BUY, "RELIANCE", 100, "500.00");
                Order sellOrder = buildOrder(2L, OrderSide.SELL, "RELIANCE", 40, "500.00");

                matchingEngine.submitOrder(buyOrder);
                matchingEngine.submitOrder(sellOrder);

                assertEquals(OrderStatus.PARTIALLY_FILLED, buyOrder.getStatus());
                assertEquals(40, buyOrder.getFilledQuantity());
                assertEquals(OrderStatus.FILLED, sellOrder.getStatus());
                assertEquals(40, sellOrder.getFilledQuantity());
        }

        @Test
        @DisplayName("Multiple partial fills — buy 100, two sellers of 30 and 70 → buyer fully filled")
        void testMultiplePartialFills() {
                Order buyOrder = buildOrder(1L, OrderSide.BUY, "RELIANCE", 100, "500.00");
                Order sellOrder1 = buildOrder(2L, OrderSide.SELL, "RELIANCE", 30, "490.00");
                Order sellOrder2 = buildOrder(3L, OrderSide.SELL, "RELIANCE", 70, "500.00");

                matchingEngine.submitOrder(sellOrder1);
                matchingEngine.submitOrder(sellOrder2);
                matchingEngine.submitOrder(buyOrder);

                assertEquals(OrderStatus.FILLED, buyOrder.getStatus());
                assertEquals(100, buyOrder.getFilledQuantity());
                assertEquals(OrderStatus.FILLED, sellOrder1.getStatus());
                assertEquals(OrderStatus.FILLED, sellOrder2.getStatus());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // NO MATCH TESTS
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("No match — buy at 450, sell at 500 → both stay PENDING")
        void testNoMatch() {
                Order buyOrder = buildOrder(1L, OrderSide.BUY, "RELIANCE", 100, "450.00");
                Order sellOrder = buildOrder(2L, OrderSide.SELL, "RELIANCE", 100, "500.00");

                matchingEngine.submitOrder(buyOrder);
                matchingEngine.submitOrder(sellOrder);

                assertEquals(OrderStatus.PENDING, buyOrder.getStatus());
                assertEquals(0, buyOrder.getFilledQuantity());
                assertEquals(OrderStatus.PENDING, sellOrder.getStatus());
                assertEquals(0, sellOrder.getFilledQuantity());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // PRICE PRIORITY TESTS
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("Price priority — buyer gets best (lowest) ask price first")
        void testPricePriority() {
                Order expensiveSell = buildOrder(1L, OrderSide.SELL, "RELIANCE", 50, "510.00");
                Order cheapSell = buildOrder(2L, OrderSide.SELL, "RELIANCE", 50, "490.00");
                Order buyOrder = buildOrder(3L, OrderSide.BUY, "RELIANCE", 50, "520.00");

                matchingEngine.submitOrder(expensiveSell);
                matchingEngine.submitOrder(cheapSell);
                matchingEngine.submitOrder(buyOrder);

                // Buy order should match with the cheaper sell first
                assertEquals(OrderStatus.FILLED, buyOrder.getStatus());
                assertEquals(OrderStatus.FILLED, cheapSell.getStatus());
                assertEquals(OrderStatus.PENDING, expensiveSell.getStatus());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // CROSS-SYMBOL ISOLATION TESTS
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("Cross-symbol isolation — RELIANCE buy doesn't match TCS sell")
        void testCrossSymbolIsolation() {
                Order buyReliance = buildOrder(1L, OrderSide.BUY, "RELIANCE", 100, "500.00");
                Order sellTCS = buildOrder(2L, OrderSide.SELL, "TCS", 100, "500.00");

                matchingEngine.submitOrder(buyReliance);
                matchingEngine.submitOrder(sellTCS);

                assertEquals(OrderStatus.PENDING, buyReliance.getStatus());
                assertEquals(OrderStatus.PENDING, sellTCS.getStatus());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // HELPER METHOD
        // ─────────────────────────────────────────────────────────────────────────

        @Test
        @DisplayName("Market buy order matches best ask price and cancels remaining quantity")
        void testMarketBuyOrderMatching() {
                Order sellOrder1 = buildOrder(1L, OrderSide.SELL, "RELIANCE", 40, "500.00");
                Order sellOrder2 = buildOrder(2L, OrderSide.SELL, "RELIANCE", 30, "510.00");
                matchingEngine.submitOrder(sellOrder1);
                matchingEngine.submitOrder(sellOrder2);

                Order marketBuy = Order.builder()
                                .id(3L)
                                .symbol("RELIANCE")
                                .side(OrderSide.BUY)
                                .orderType(com.trading.platform.entity.OrderType.MARKET)
                                .quantity(100)
                                .price(null)
                                .status(OrderStatus.PENDING)
                                .filledQuantity(0)
                                .build();

                matchingEngine.submitOrder(marketBuy);

                assertEquals(OrderStatus.CANCELLED, marketBuy.getStatus(), "Market order remaining portion should be CANCELLED");
                assertEquals(70, marketBuy.getFilledQuantity());
                assertEquals(OrderStatus.FILLED, sellOrder1.getStatus());
                assertEquals(OrderStatus.FILLED, sellOrder2.getStatus());
        }

        @Test
        @DisplayName("Cancel removes order from book — later opposite order does not match")
        void testCancelRemovesFromOrderBook() {
                Order sellOrder = buildOrder(1L, OrderSide.SELL, "RELIANCE", 50, "500.00");
                matchingEngine.submitOrder(sellOrder);
                assertEquals(new BigDecimal("500.00"), matchingEngine.getOrderBook("RELIANCE").getBestAsk());

                matchingEngine.cancelOrder(sellOrder);
                assertEquals(BigDecimal.ZERO, matchingEngine.getOrderBook("RELIANCE").getBestAsk());

                Order buyOrder = buildOrder(2L, OrderSide.BUY, "RELIANCE", 50, "500.00");
                matchingEngine.submitOrder(buyOrder);

                assertEquals(OrderStatus.PENDING, buyOrder.getStatus());
                assertEquals(0, buyOrder.getFilledQuantity());
                assertEquals(OrderStatus.PENDING, sellOrder.getStatus()); // cancel only removes from book in unit test
        }

        @Test
        @DisplayName("Partial fills update weighted averagePrice on buy order")
        void testAveragePriceOnPartialFills() {
                Order sell1 = buildOrder(1L, OrderSide.SELL, "RELIANCE", 40, "490.00");
                Order sell2 = buildOrder(2L, OrderSide.SELL, "RELIANCE", 60, "510.00");
                matchingEngine.submitOrder(sell1);
                matchingEngine.submitOrder(sell2);

                Order buy = buildOrder(3L, OrderSide.BUY, "RELIANCE", 100, "520.00");
                matchingEngine.submitOrder(buy);

                assertEquals(OrderStatus.FILLED, buy.getStatus());
                assertEquals(100, buy.getFilledQuantity());
                // (490*40 + 510*60) / 100 = 502
                assertEquals(0, new BigDecimal("502.0000").compareTo(buy.getAveragePrice()));
        }

        @Test
        @DisplayName("Successful match publishes OrderMatched and TradeExecuted Kafka events")
        void testKafkaEventsPublishedOnMatch() {
                User buyer = new User();
                buyer.setId(10L);
                User seller = new User();
                seller.setId(20L);

                Order sellOrder = buildOrder(1L, OrderSide.SELL, "RELIANCE", 10, "500.00");
                sellOrder.setUser(seller);
                Order buyOrder = buildOrder(2L, OrderSide.BUY, "RELIANCE", 10, "500.00");
                buyOrder.setUser(buyer);

                when(portfolioRepository.findByUser(any())).thenReturn(java.util.Optional.empty());

                matchingEngine.submitOrder(sellOrder);
                matchingEngine.submitOrder(buyOrder);

                assertEquals(OrderStatus.FILLED, buyOrder.getStatus());
                org.mockito.Mockito.verify(orderEventProducer, org.mockito.Mockito.atLeastOnce())
                                .publishOrderMatched(any());
                org.mockito.Mockito.verify(orderEventProducer, org.mockito.Mockito.atLeastOnce())
                                .publishTradeExecuted(any());
        }

        private Order buildOrder(Long id, OrderSide side, String symbol, int quantity, String price) {
                return Order.builder()
                                .id(id)
                                .symbol(symbol)
                                .side(side)
                                .orderType(com.trading.platform.entity.OrderType.LIMIT)
                                .quantity(quantity)
                                .price(new BigDecimal(price))
                                .status(OrderStatus.PENDING)
                                .filledQuantity(0)
                                .build();
        }
}
