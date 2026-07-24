package com.trading.platform.engine;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.entity.OrderType;
import com.trading.platform.event.OrderEventProducer;
import com.trading.platform.repository.OrderRepository;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.TradeRepository;
import com.trading.platform.service.TradeSettlementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

/**
 * Concurrency tests: different symbols can match in parallel (per-symbol locks).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Matching Engine Concurrency Tests")
class MatchingEngineConcurrencyTest {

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

    @BeforeEach
    void setUp() {
        when(orderRepository.findByStatusIn(anyList())).thenReturn(Collections.emptyList());
        matchingEngine.rebuildOrderBooks();
    }

    @Test
    @DisplayName("Different symbols match concurrently without deadlock")
    void testCrossSymbolParallelMatching() throws Exception {
        matchingEngine.submitOrder(limit(1L, OrderSide.SELL, "RELIANCE", 10, "500"));
        matchingEngine.submitOrder(limit(2L, OrderSide.SELL, "TCS", 10, "3000"));

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger failures = new AtomicInteger();

        Order buyReliance = limit(3L, OrderSide.BUY, "RELIANCE", 10, "500");
        Order buyTcs = limit(4L, OrderSide.BUY, "TCS", 10, "3000");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        pool.submit(() -> runMatch(start, done, failures, buyReliance));
        pool.submit(() -> runMatch(start, done, failures, buyTcs));

        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS), "Both matches should finish");
        pool.shutdownNow();

        assertEquals(0, failures.get());
        assertEquals(OrderStatus.FILLED, buyReliance.getStatus());
        assertEquals(OrderStatus.FILLED, buyTcs.getStatus());
    }

    private void runMatch(CountDownLatch start, CountDownLatch done, AtomicInteger failures, Order order) {
        try {
            start.await();
            matchingEngine.submitOrder(order);
        } catch (Exception e) {
            failures.incrementAndGet();
        } finally {
            done.countDown();
        }
    }

    private Order limit(Long id, OrderSide side, String symbol, int qty, String price) {
        return Order.builder()
                .id(id)
                .symbol(symbol)
                .side(side)
                .orderType(OrderType.LIMIT)
                .quantity(qty)
                .price(new BigDecimal(price))
                .status(OrderStatus.PENDING)
                .filledQuantity(0)
                .build();
    }
}
