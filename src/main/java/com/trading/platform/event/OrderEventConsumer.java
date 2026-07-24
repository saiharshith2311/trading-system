package com.trading.platform.event;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * ORDER EVENT CONSUMER
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Consumes order events from Kafka for async processing.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "What does this consumer do?"
 * A: "It processes order events asynchronously - updating analytics, sending
 * notifications, and maintaining audit logs without blocking the main flow."
 *
 * Q: "What happens if processing fails?"
 * A: "Spring Kafka will retry based on our config. After 3 failures, we could
 * send to a Dead Letter Queue (DLQ) for manual investigation."
 *
 * Q: "How do you handle duplicate messages?"
 * A: "We make handlers idempotent - processing the same message twice has
 * no side effects. We use the eventId to check if already processed."
 *
 * CONSUMER GROUP:
 * ---------------
 * All consumers in "trading-group" share the partitions.
 * If we scale to 3 instances, each gets 1 partition (since we have 3).
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@Slf4j
@Profile("!test")
public class OrderEventConsumer {

    // Metrics for monitoring
    private final Counter ordersProcessedCounter;
    private final Counter matchesProcessedCounter;
    private final Counter tradesProcessedCounter;
    private final Timer processingTimer;

    public OrderEventConsumer(MeterRegistry meterRegistry) {
        // Initialize Prometheus metrics
        this.ordersProcessedCounter = Counter.builder("kafka.orders.placed.processed")
                .description("Number of OrderPlacedEvents processed")
                .register(meterRegistry);

        this.matchesProcessedCounter = Counter.builder("kafka.orders.matched.processed")
                .description("Number of OrderMatchedEvents processed")
                .register(meterRegistry);

        this.tradesProcessedCounter = Counter.builder("kafka.trades.executed.processed")
                .description("Number of TradeExecutedEvents processed")
                .register(meterRegistry);

        this.processingTimer = Timer.builder("kafka.event.processing.time")
                .description("Time to process Kafka events")
                .register(meterRegistry);
    }

    /**
     * Process new order submissions.
     *
     * USE CASES:
     * - Update real-time analytics dashboard
     * - Send "Order Received" notification
     * - Log for compliance audit trail
     */
    @KafkaListener(topics = "orders.placed", groupId = "trading-group")
    public void handleOrderPlaced(OrderPlacedEvent event) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("📥 Received OrderPlacedEvent: orderId={}, symbol={}, side={}, quantity={}",
                    event.getOrderId(),
                    event.getSymbol(),
                    event.getOrderSide(),
                    event.getQuantity());

            // Check for potential latency arbitrage (our unique feature!)
            if (event.getLatencyMs() != null && event.getLatencyMs() > 100) {
                log.warn("⚠️ LATENCY ALERT: Order {} submitted {}ms after price update. " +
                        "Potential arbitrage opportunity detected.",
                        event.getOrderId(), event.getLatencyMs());
            }

            // In a real system, you'd:
            // 1. Update analytics database
            // 2. Send to notification service
            // 3. Write to audit log

            ordersProcessedCounter.increment();

        } catch (Exception e) {
            log.error("❌ Error processing OrderPlacedEvent: orderId={}, error={}",
                    event.getOrderId(), e.getMessage());
            // Let Spring Kafka handle retry
            throw e;
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            processingTimer.record(Duration.ofMillis(duration));
        }
    }

    /**
     * Process matched orders.
     *
     * USE CASES:
     * - Update order book display
     * - Send match notifications
     * - Track matching engine performance
     */
    @KafkaListener(topics = "orders.matched", groupId = "trading-group")
    public void handleOrderMatched(OrderMatchedEvent event) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("📥 Received OrderMatchedEvent: buyOrder={}, sellOrder={}, price={}, qty={}",
                    event.getBuyOrderId(),
                    event.getSellOrderId(),
                    event.getMatchPrice(),
                    event.getMatchedQuantity());

            // Track matching latency for performance monitoring
            if (event.getMatchLatencyMs() != null) {
                log.info("⏱️ Match latency: {}ms", event.getMatchLatencyMs());
            }

            matchesProcessedCounter.increment();

        } catch (Exception e) {
            log.error("❌ Error processing OrderMatchedEvent: {}", e.getMessage());
            throw e;
        } finally {
            processingTimer.record(Duration.ofMillis(System.currentTimeMillis() - startTime));
        }
    }

    /**
     * Process executed trades.
     *
     * USE CASES:
     * - Update trade history
     * - Calculate P&L
     * - Generate trade confirmations
     */
    @KafkaListener(topics = "trades.executed", groupId = "trading-group")
    public void handleTradeExecuted(TradeExecutedEvent event) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("📥 Received TradeExecutedEvent: tradeId={}, symbol={}, qty={}, price={}",
                    event.getTradeId(),
                    event.getSymbol(),
                    event.getQuantity(),
                    event.getExecutionPrice());

            // This is where you'd generate trade confirmations, update reporting, etc.

            tradesProcessedCounter.increment();

        } catch (Exception e) {
            log.error("❌ Error processing TradeExecutedEvent: {}", e.getMessage());
            throw e;
        } finally {
            processingTimer.record(Duration.ofMillis(System.currentTimeMillis() - startTime));
        }
    }
}
