package com.trading.platform.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * ORDER PLACED EVENT
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Published when a user submits a new order.
 * This is the FIRST event in the order lifecycle.
 *
 * EVENT FLOW:
 * -----------
 * User clicks "Buy" → OrderController → OrderService → Kafka (orders.placed)
 * ↓
 * MatchingEngine consumes and processes
 *
 * WHY EVENTS INSTEAD OF DIRECT CALLS?
 * ------------------------------------
 * 1. Decoupling: Order service doesn't need to know who processes orders
 * 2. Resilience: If matching engine is down, orders are saved in Kafka
 * 3. Replay: Can replay events for debugging or rebuilding state
 * 4. Scaling: Multiple consumers can process orders in parallel
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderPlacedEvent {

    // Unique identifier for tracking this event
    private String eventId;

    // Timestamp when order was submitted
    private Instant timestamp;

    // The order details
    private Long orderId;
    private Long userId;
    private String symbol;
    private String orderType; // MARKET, LIMIT
    private String orderSide; // BUY, SELL
    private Integer quantity;
    private BigDecimal price; // Null for market orders
    private BigDecimal totalValue; // quantity * price

    // For latency tracking (our unique feature!)
    private Instant priceTimestamp; // When was the price last updated?
    private Long latencyMs; // Time between price update and order
}
