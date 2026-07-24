package com.trading.platform.router;

import com.trading.platform.dto.order.OrderRequest;
import com.trading.platform.metrics.TradingMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * SMART ORDER ROUTER with Latency Arbitrage Detection
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * THIS IS THE UNIQUE FEATURE THAT MAKES YOUR PROJECT STAND OUT!
 *
 * WHAT IS LATENCY ARBITRAGE?
 * --------------------------
 * In real markets, some traders use faster connections to see price updates
 * before others. They can then trade on "stale" prices before others react.
 *
 * Example:
 * 1. Stock price updates at T=0ms
 * 2. Fast trader sees update at T=1ms
 * 3. Slow trader still sees old price at T=100ms
 * 4. Fast trader buys from slow trader at old (lower) price
 * 5. Fast trader immediately sells at new (higher) price
 *
 * HOW WE DETECT IT:
 * -----------------
 * We track when each stock's price was last updated. When an order comes in,
 * we compare:
 * - Time of price update (when did we get the latest price?)
 * - Time of order submission (when did user click "Buy"?)
 *
 * If the gap is too large (>100ms), we flag it as potential arbitrage.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "What makes your project unique?"
 * A: "I implemented a Smart Order Router with latency arbitrage detection.
 * It tracks price update timestamps and flags orders that might be
 * exploiting stale prices - similar to what exchanges do for compliance."
 *
 * Q: "Why is this important?"
 * A: "Regulators like SEC and FCA require brokers to detect and prevent
 * market manipulation. This shows I understand market microstructure."
 *
 * Q: "How would you extend this in production?"
 * A: "I'd add machine learning to detect patterns, integrate with compliance
 * systems, and implement order rejection for suspicious activity."
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@Slf4j
public class SmartOrderRouter {

    // Track when each symbol's price was last updated
    private final Map<String, Instant> lastPriceUpdateTime = new ConcurrentHashMap<>();

    // Configurable threshold (default 100ms from application.yml)
    @Value("${trading.latency-arbitrage-threshold-ms:100}")
    private long latencyThresholdMs;

    // Metrics for monitoring
    private final Counter arbitrageDetectedCounter;
    private final Counter ordersAnalyzedCounter;

    public SmartOrderRouter(MeterRegistry meterRegistry) {
        this.arbitrageDetectedCounter = Counter.builder("trading.arbitrage.detected")
                .description("Number of potential arbitrage attempts detected")
                .register(meterRegistry);

        this.ordersAnalyzedCounter = Counter.builder("trading.orders.analyzed")
                .description("Number of orders analyzed by Smart Order Router")
                .register(meterRegistry);
    }

    /**
     * Record when a price was updated for a symbol.
     * Called by YahooFinanceService/MarketDataService when prices refresh.
     */
    public void recordPriceUpdate(String symbol) {
        lastPriceUpdateTime.put(symbol.toUpperCase(), Instant.now());
    }

    /**
     * Analyze an incoming order for potential latency arbitrage.
     *
     * @param request The order being placed
     * @return Analysis result with latency information
     */
    public OrderAnalysis analyzeOrder(OrderRequest request) {
        ordersAnalyzedCounter.increment();

        String symbol = request.getSymbol().toUpperCase();
        Instant now = Instant.now();

        // Get last price update time for this symbol
        Instant lastUpdate = lastPriceUpdateTime.get(symbol);

        OrderAnalysis analysis = new OrderAnalysis();
        analysis.setSymbol(symbol);
        analysis.setAnalyzedAt(now);

        if (lastUpdate == null) {
            // No price update recorded - might be first order for this symbol
            analysis.setLatencyMs(0L);
            analysis.setPotentialArbitrage(false);
            analysis.setReason("No price update recorded for symbol");
            return analysis;
        }

        // Calculate how long since last price update
        long latencyMs = Duration.between(lastUpdate, now).toMillis();
        analysis.setLatencyMs(latencyMs);
        analysis.setLastPriceUpdate(lastUpdate);

        // Check if order submission is suspiciously late
        if (latencyMs > latencyThresholdMs) {
            analysis.setPotentialArbitrage(true);
            analysis.setReason(String.format(
                    "Order submitted %dms after last price update (threshold: %dms)",
                    latencyMs, latencyThresholdMs));

            arbitrageDetectedCounter.increment();

            // Log for compliance audit trail
            log.warn("⚠️ ARBITRAGE ALERT: {} order for {} - {}ms since price update. " +
                    "User may be trading on stale price.",
                    request.getSide(), symbol, latencyMs);

        } else {
            analysis.setPotentialArbitrage(false);
            analysis.setReason("Order timing within acceptable range");
        }

        return analysis;
    }

    /**
     * Get current latency for a symbol (for display/monitoring).
     */
    public long getCurrentLatencyMs(String symbol) {
        Instant lastUpdate = lastPriceUpdateTime.get(symbol.toUpperCase());
        if (lastUpdate == null) {
            return -1;
        }
        return Duration.between(lastUpdate, Instant.now()).toMillis();
    }

    /**
     * Analysis result for an order.
     */
    @lombok.Data
    public static class OrderAnalysis {
        private String symbol;
        private Instant analyzedAt;
        private Instant lastPriceUpdate;
        private Long latencyMs;
        private boolean potentialArbitrage;
        private String reason;
    }
}
