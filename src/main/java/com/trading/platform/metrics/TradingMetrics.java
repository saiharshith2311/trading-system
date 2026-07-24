package com.trading.platform.metrics;

import io.micrometer.core.instrument.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * TRADING METRICS
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Custom Prometheus metrics for monitoring trading platform performance.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "What metrics do you track?"
 * A: "We track order latency (P50/P95/P99), matching engine throughput,
 * cache hit rates, WebSocket connections, and circuit breaker states."
 *
 * Q: "Why these specific metrics?"
 * A: "These are SLI/SLO metrics - they tell us if we're meeting our
 * performance requirements. P99 latency under 50ms is our SLO."
 *
 * Q: "How do you visualize them?"
 * A: "Grafana dashboards pulling from Prometheus. We have alerts for
 * when P99 exceeds threshold or circuit breaker opens."
 *
 * METRIC TYPES:
 * -------------
 * Counter → Monotonically increasing (total orders, errors)
 * Gauge → Current value (active connections, queue size)
 * Timer → Duration measurements (latency with percentiles)
 * Histogram → Distribution of values (order sizes)
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Component
@Slf4j
public class TradingMetrics {

    private final MeterRegistry registry;

    // ─────────────────────────────────────────────────────────────────────────────
    // COUNTERS - Track totals
    // ─────────────────────────────────────────────────────────────────────────────
    private final Counter ordersPlacedCounter;
    private final Counter ordersMatchedCounter;
    private final Counter ordersCancelledCounter;
    private final Counter ordersRejectedCounter;

    // ─────────────────────────────────────────────────────────────────────────────
    // GAUGES - Track current state
    // ─────────────────────────────────────────────────────────────────────────────
    private final AtomicInteger activeWebSocketConnections = new AtomicInteger(0);
    private final AtomicInteger orderBookDepth = new AtomicInteger(0);

    // ─────────────────────────────────────────────────────────────────────────────
    // TIMERS - Track latency with percentiles
    // ─────────────────────────────────────────────────────────────────────────────
    private final Timer orderPlacementTimer;
    private final Timer orderMatchingTimer;
    private final Timer priceFetchTimer;

    // ─────────────────────────────────────────────────────────────────────────────
    // CACHE METRICS
    // ─────────────────────────────────────────────────────────────────────────────
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;

    public TradingMetrics(MeterRegistry registry) {
        this.registry = registry;

        // Initialize counters
        this.ordersPlacedCounter = Counter.builder("trading.orders.placed")
                .description("Total orders placed")
                .register(registry);

        this.ordersMatchedCounter = Counter.builder("trading.orders.matched")
                .description("Total orders matched")
                .register(registry);

        this.ordersCancelledCounter = Counter.builder("trading.orders.cancelled")
                .description("Total orders cancelled")
                .register(registry);

        this.ordersRejectedCounter = Counter.builder("trading.orders.rejected")
                .description("Total orders rejected")
                .register(registry);

        // Initialize gauges
        Gauge.builder("trading.websocket.connections", activeWebSocketConnections, AtomicInteger::get)
                .description("Active WebSocket connections")
                .register(registry);

        Gauge.builder("trading.orderbook.depth", orderBookDepth, AtomicInteger::get)
                .description("Current order book depth")
                .register(registry);

        // Initialize timers with percentiles
        this.orderPlacementTimer = Timer.builder("trading.order.placement.latency")
                .description("Order placement latency")
                .publishPercentiles(0.5, 0.95, 0.99) // P50, P95, P99
                .register(registry);

        this.orderMatchingTimer = Timer.builder("trading.order.matching.latency")
                .description("Order matching engine latency")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);

        this.priceFetchTimer = Timer.builder("trading.price.fetch.latency")
                .description("Price fetch latency (Yahoo Finance + cache)")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);

        // Cache metrics
        this.cacheHitCounter = Counter.builder("trading.cache.hits")
                .description("Cache hit count")
                .register(registry);

        this.cacheMissCounter = Counter.builder("trading.cache.misses")
                .description("Cache miss count")
                .register(registry);
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // PUBLIC METHODS - Called by services to record metrics
    // ─────────────────────────────────────────────────────────────────────────────

    public void recordOrderPlaced() {
        ordersPlacedCounter.increment();
    }

    public void recordOrderMatched() {
        ordersMatchedCounter.increment();
    }

    public void recordOrderCancelled() {
        ordersCancelledCounter.increment();
    }

    public void recordOrderRejected() {
        ordersRejectedCounter.increment();
    }

    public void recordCacheHit() {
        cacheHitCounter.increment();
    }

    public void recordCacheMiss() {
        cacheMissCounter.increment();
    }

    public void setWebSocketConnections(int count) {
        activeWebSocketConnections.set(count);
    }

    public void incrementWebSocketConnections() {
        activeWebSocketConnections.incrementAndGet();
    }

    public void decrementWebSocketConnections() {
        activeWebSocketConnections.decrementAndGet();
    }

    public void setOrderBookDepth(int depth) {
        orderBookDepth.set(depth);
    }

    /**
     * Record order placement latency.
     * Usage: metrics.recordOrderPlacementLatency(() ->
     * orderService.placeOrder(order));
     */
    public <T> T recordOrderPlacementLatency(java.util.function.Supplier<T> operation) {
        return orderPlacementTimer.record(operation);
    }

    public <T> T recordOrderMatchingLatency(java.util.function.Supplier<T> operation) {
        return orderMatchingTimer.record(operation);
    }

    /** Record matching-engine duration in milliseconds. */
    public void recordOrderMatchingDuration(long durationMs) {
        orderMatchingTimer.record(java.time.Duration.ofMillis(durationMs));
    }

    /** Record total order-placement duration in milliseconds (for logs + Prometheus). */
    public void recordOrderPlacementDuration(long durationMs) {
        orderPlacementTimer.record(java.time.Duration.ofMillis(durationMs));
    }

    public <T> T recordPriceFetchLatency(java.util.function.Supplier<T> operation) {
        return priceFetchTimer.record(operation);
    }

    /**
     * Get current cache hit rate.
     * Useful for logging and dashboard display.
     */
    public double getCacheHitRate() {
        double hits = cacheHitCounter.count();
        double misses = cacheMissCounter.count();
        double total = hits + misses;
        return total > 0 ? (hits / total) * 100 : 0;
    }
}
