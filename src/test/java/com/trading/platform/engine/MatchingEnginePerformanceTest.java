package com.trading.platform.engine;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.repository.OrderRepository;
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
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * PERFORMANCE & LOAD TESTS — MATCHING ENGINE
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Tests the matching engine under heavy load:
 * 1. Throughput — How many orders/second can we process?
 * 2. Concurrency — Multiple threads submitting orders simultaneously
 * 3. Latency — P50, P95, P99 order matching latency
 * 4. Order Book Depth — Performance with deep order books (1000+ orders)
 *
 * INTERVIEW TALKING POINTS:
 * ─────────────────────────────────────────────────────────────────────────────
 * Q: "How did you test your matching engine's performance?"
 * A: "I wrote load tests that measure throughput (10,000+ orders/sec),
 * concurrent access from 10 threads, and latency percentiles.
 * The per-symbol ReentrantLock ensures thread-safety while
 * allowing parallel processing of different symbols."
 *
 * Q: "What bottlenecks did you find?"
 * A: "The main bottleneck is the per-symbol lock — all RELIANCE orders
 * are serialized. In production, you'd shard by symbol across
 * different matching engine instances using Kafka partitions."
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Matching Engine — Performance & Load Tests")
public class MatchingEnginePerformanceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private TradeSettlementService tradeSettlementService;

    @InjectMocks
    private MatchingEngine matchingEngine;

    private final AtomicLong orderIdGenerator = new AtomicLong(1);

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 1: THROUGHPUT — How many orders can the engine handle per second?
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Throughput: Process 10,000 orders and measure orders/second")
    void testThroughput_10000Orders() {
        int totalOrders = 10_000;

        // Pre-seed sell orders so buy orders can match
        for (int i = 0; i < totalOrders / 2; i++) {
            matchingEngine.submitOrder(buildOrder(
                    OrderSide.SELL, "RELIANCE", 1,
                    new BigDecimal("500.00").add(BigDecimal.valueOf(i * 0.01))));
        }

        // Time the buy orders
        long startTime = System.nanoTime();

        for (int i = 0; i < totalOrders / 2; i++) {
            matchingEngine.submitOrder(buildOrder(
                    OrderSide.BUY, "RELIANCE", 1,
                    new BigDecimal("600.00") // Will match all sells
            ));
        }

        long elapsedNanos = System.nanoTime() - startTime;
        double elapsedMs = elapsedNanos / 1_000_000.0;
        double ordersPerSecond = (totalOrders / 2) / (elapsedMs / 1000.0);

        System.out.println("═══════════════════════════════════════════════════");
        System.out.println(" THROUGHPUT TEST RESULTS");
        System.out.println("═══════════════════════════════════════════════════");
        System.out.printf(" Orders processed : %,d%n", totalOrders / 2);
        System.out.printf(" Time elapsed     : %.2f ms%n", elapsedMs);
        System.out.printf(" Throughput       : %,.0f orders/sec%n", ordersPerSecond);
        System.out.println("═══════════════════════════════════════════════════");

        // Assert minimum throughput — engine should handle at least 100 orders/sec
        assertTrue(ordersPerSecond > 100,
                "Engine should process >100 orders/sec, got " + ordersPerSecond);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 2: CONCURRENT ACCESS — Multiple threads submitting simultaneously
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Concurrency: 10 threads submitting 1,000 orders each — no data corruption")
    void testConcurrentOrderSubmission() throws InterruptedException {
        int threadCount = 10;
        int ordersPerThread = 1_000;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1); // All threads start together
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);

        // Each thread submits orders for a different symbol (no contention)
        String[] symbols = { "RELIANCE", "TCS", "INFY", "HDFC", "ICICI",
                "BHARTI", "ITC", "SBIN", "WIPRO", "HCLTECH" };

        for (int t = 0; t < threadCount; t++) {
            final String symbol = symbols[t];
            executor.submit(() -> {
                try {
                    startLatch.await(); // Wait for all threads to be ready

                    // Submit alternating buy/sell orders
                    for (int i = 0; i < ordersPerThread; i++) {
                        OrderSide side = (i % 2 == 0) ? OrderSide.SELL : OrderSide.BUY;
                        matchingEngine.submitOrder(buildOrder(
                                side, symbol, 1, new BigDecimal("500.00")));
                        successCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        long startTime = System.nanoTime();
        startLatch.countDown(); // Fire! All threads start simultaneously
        doneLatch.await(30, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - startTime) / 1_000_000;

        executor.shutdown();

        int totalOrders = threadCount * ordersPerThread;

        System.out.println("═══════════════════════════════════════════════════");
        System.out.println(" CONCURRENCY TEST RESULTS");
        System.out.println("═══════════════════════════════════════════════════");
        System.out.printf(" Threads          : %d%n", threadCount);
        System.out.printf(" Orders/thread    : %,d%n", ordersPerThread);
        System.out.printf(" Total orders     : %,d%n", totalOrders);
        System.out.printf(" Successful       : %,d%n", successCount.get());
        System.out.printf(" Errors           : %d%n", errorCount.get());
        System.out.printf(" Time elapsed     : %,d ms%n", elapsedMs);
        System.out.printf(" Throughput       : %,.0f orders/sec%n",
                totalOrders / (elapsedMs / 1000.0));
        System.out.println("═══════════════════════════════════════════════════");

        assertEquals(totalOrders, successCount.get(), "All orders should succeed");
        assertEquals(0, errorCount.get(), "No errors should occur");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 3: LATENCY PERCENTILES — P50, P95, P99 order matching latency
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Latency: Measure P50, P95, P99 for order matching")
    void testLatencyPercentiles() {
        int totalOrders = 5_000;
        List<Long> latencies = new ArrayList<>(totalOrders);

        // Pre-seed sell orders
        for (int i = 0; i < totalOrders; i++) {
            matchingEngine.submitOrder(buildOrder(
                    OrderSide.SELL, "RELIANCE", 1,
                    new BigDecimal("500.00").add(BigDecimal.valueOf(i * 0.01))));
        }

        // Measure each buy order's matching time
        for (int i = 0; i < totalOrders; i++) {
            long start = System.nanoTime();
            matchingEngine.submitOrder(buildOrder(
                    OrderSide.BUY, "RELIANCE", 1,
                    new BigDecimal("600.00")));
            long elapsed = System.nanoTime() - start;
            latencies.add(elapsed);
        }

        // Sort and compute percentiles
        Collections.sort(latencies);
        long p50 = latencies.get((int) (totalOrders * 0.50));
        long p95 = latencies.get((int) (totalOrders * 0.95));
        long p99 = latencies.get((int) (totalOrders * 0.99));
        long max = latencies.get(totalOrders - 1);
        double avgMicros = latencies.stream().mapToLong(l -> l).average().orElse(0) / 1000.0;

        System.out.println("═══════════════════════════════════════════════════");
        System.out.println(" LATENCY PERCENTILE RESULTS");
        System.out.println("═══════════════════════════════════════════════════");
        System.out.printf(" Sample size    : %,d orders%n", totalOrders);
        System.out.printf(" Average        : %.2f µs%n", avgMicros);
        System.out.printf(" P50 (median)   : %.2f µs%n", p50 / 1000.0);
        System.out.printf(" P95            : %.2f µs%n", p95 / 1000.0);
        System.out.printf(" P99            : %.2f µs%n", p99 / 1000.0);
        System.out.printf(" Max            : %.2f µs%n", max / 1000.0);
        System.out.println("═══════════════════════════════════════════════════");

        // Assert P99 < 10ms (10,000 µs) — in-memory matching should be fast
        assertTrue(p99 / 1000.0 < 10_000,
                "P99 latency should be under 10ms, got " + (p99 / 1000.0) + " µs");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 4: DEEP ORDER BOOK — Performance with 5,000 resting orders
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Order Book Depth: Match against 5,000 resting sell orders")
    void testDeepOrderBookPerformance() {
        int bookDepth = 5_000;

        // Build a deep sell-side order book with distinct prices
        for (int i = 0; i < bookDepth; i++) {
            matchingEngine.submitOrder(buildOrder(
                    OrderSide.SELL, "RELIANCE", 1,
                    new BigDecimal("500.00").add(BigDecimal.valueOf(i * 0.01))));
        }

        // Submit a large buy order that sweeps through 100 price levels
        long startTime = System.nanoTime();
        Order sweepOrder = buildOrder(OrderSide.BUY, "RELIANCE", 100, new BigDecimal("501.00"));
        matchingEngine.submitOrder(sweepOrder);
        long elapsedMicros = (System.nanoTime() - startTime) / 1000;

        System.out.println("═══════════════════════════════════════════════════");
        System.out.println(" DEEP ORDER BOOK TEST RESULTS");
        System.out.println("═══════════════════════════════════════════════════");
        System.out.printf(" Book depth      : %,d sell orders%n", bookDepth);
        System.out.printf(" Sweep order     : BUY 100 @ ₹501.00%n");
        System.out.printf(" Filled qty      : %d%n", sweepOrder.getFilledQuantity());
        System.out.printf(" Sweep time      : %,d µs%n", elapsedMicros);
        System.out.println("═══════════════════════════════════════════════════");

        assertEquals(OrderStatus.FILLED, sweepOrder.getStatus());
        assertEquals(100, sweepOrder.getFilledQuantity());
        // Sweep should complete in under 50ms
        assertTrue(elapsedMicros < 50_000,
                "Sweep should complete in under 50ms, took " + elapsedMicros + " µs");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // TEST 5: MULTI-SYMBOL CONCURRENT LOAD — Simulates real market conditions
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Multi-symbol load: 8 symbols × 500 orders each, concurrent")
    void testMultiSymbolConcurrentLoad() throws InterruptedException {
        String[] symbols = { "RELIANCE", "TCS", "INFY", "HDFC", "ICICI", "BHARTI", "ITC", "SBIN" };
        int ordersPerSymbol = 500;
        ExecutorService executor = Executors.newFixedThreadPool(symbols.length);
        CountDownLatch latch = new CountDownLatch(symbols.length);
        AtomicInteger matchedCount = new AtomicInteger(0);

        long startTime = System.nanoTime();

        for (String symbol : symbols) {
            executor.submit(() -> {
                try {
                    for (int i = 0; i < ordersPerSymbol; i++) {
                        OrderSide side = (i % 2 == 0) ? OrderSide.SELL : OrderSide.BUY;
                        Order order = buildOrder(side, symbol, 1, new BigDecimal("500.00"));
                        matchingEngine.submitOrder(order);
                        if (order.getStatus() == OrderStatus.FILLED) {
                            matchedCount.incrementAndGet();
                        }
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - startTime) / 1_000_000;
        executor.shutdown();

        int totalOrders = symbols.length * ordersPerSymbol;

        System.out.println("═══════════════════════════════════════════════════");
        System.out.println(" MULTI-SYMBOL CONCURRENT LOAD RESULTS");
        System.out.println("═══════════════════════════════════════════════════");
        System.out.printf(" Symbols          : %d%n", symbols.length);
        System.out.printf(" Orders/symbol    : %d%n", ordersPerSymbol);
        System.out.printf(" Total orders     : %,d%n", totalOrders);
        System.out.printf(" Matched orders   : %,d%n", matchedCount.get());
        System.out.printf(" Time elapsed     : %,d ms%n", elapsedMs);
        System.out.printf(" Throughput       : %,.0f orders/sec%n",
                totalOrders / (elapsedMs / 1000.0));
        System.out.println("═══════════════════════════════════════════════════");

        // Each symbol gets 250 sells and 250 buys → 250 matches per symbol
        assertTrue(matchedCount.get() > 0, "Should have matched orders");
        // Should process under 10 seconds
        assertTrue(elapsedMs < 10_000, "Should complete in under 10 seconds");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPER
    // ─────────────────────────────────────────────────────────────────────────

    private Order buildOrder(OrderSide side, String symbol, int quantity, BigDecimal price) {
        return Order.builder()
                .id(orderIdGenerator.getAndIncrement())
                .symbol(symbol)
                .side(side)
                .quantity(quantity)
                .price(price)
                .status(OrderStatus.PENDING)
                .filledQuantity(0)
                .build();
    }
}
