package com.trading.platform.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * ORDER EVENT PRODUCER
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Publishes order lifecycle events to Kafka topics.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "How do you handle failed message publishing?"
 * A: "We use CompletableFuture callbacks - on failure, we log the error and
 * could implement retry logic or save to a local queue for later."
 *
 * Q: "How do you ensure message ordering?"
 * A: "We use the orderId as the Kafka key - all messages for the same order
 * go to the same partition, guaranteeing order within that partition."
 *
 * Q: "What happens if Kafka is down?"
 * A: "The send() method will eventually timeout and trigger the error callback.
 * We could implement a circuit breaker around Kafka calls for faster failure."
 *
 * TOPIC MAPPING:
 * --------------
 * OrderPlacedEvent → orders.placed
 * OrderMatchedEvent → orders.matched
 * TradeExecutedEvent → trades.executed
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderEventProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    // Topic names as constants for easy maintenance
    private static final String TOPIC_ORDERS_PLACED = "orders.placed";
    private static final String TOPIC_ORDERS_MATCHED = "orders.matched";
    private static final String TOPIC_TRADES_EXECUTED = "trades.executed";

    /**
     * Publish an OrderPlacedEvent when user submits an order.
     *
     * WHY ASYNC?
     * ----------
     * We don't want the HTTP request to wait for Kafka acknowledgment.
     * The order is already saved to the database - Kafka is for downstream
     * systems (analytics, notifications, audit).
     */
    public void publishOrderPlaced(OrderPlacedEvent event) {
        String key = String.valueOf(event.getOrderId());

        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_ORDERS_PLACED, key, event);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("📤 Published OrderPlacedEvent: orderId={}, topic={}, partition={}",
                        event.getOrderId(),
                        result.getRecordMetadata().topic(),
                        result.getRecordMetadata().partition());
            } else {
                // In production: implement retry queue or save to DLQ
                log.error("❌ Failed to publish OrderPlacedEvent: orderId={}, error={}",
                        event.getOrderId(), ex.getMessage());
            }
        });
    }

    /**
     * Publish an OrderMatchedEvent when matching engine pairs orders.
     */
    public void publishOrderMatched(OrderMatchedEvent event) {
        // Use buyOrderId as key to keep all events for that order in same partition
        String key = String.valueOf(event.getBuyOrderId());

        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_ORDERS_MATCHED, key, event);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("📤 Published OrderMatchedEvent: buyOrderId={}, sellOrderId={}, price={}",
                        event.getBuyOrderId(),
                        event.getSellOrderId(),
                        event.getMatchPrice());
            } else {
                log.error("❌ Failed to publish OrderMatchedEvent: {}", ex.getMessage());
            }
        });
    }

    /**
     * Publish a TradeExecutedEvent when trade is settled.
     */
    public void publishTradeExecuted(TradeExecutedEvent event) {
        String key = String.valueOf(event.getTradeId());

        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(TOPIC_TRADES_EXECUTED, key, event);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("📤 Published TradeExecutedEvent: tradeId={}, symbol={}, quantity={}, price={}",
                        event.getTradeId(),
                        event.getSymbol(),
                        event.getQuantity(),
                        event.getExecutionPrice());
            } else {
                log.error("❌ Failed to publish TradeExecutedEvent: {}", ex.getMessage());
            }
        });
    }
}
