package com.trading.platform.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * ORDER MATCHED EVENT
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Published when the Matching Engine matches a buy order with a sell order.
 * This is the SECOND event in the order lifecycle.
 *
 * MATCHING ENGINE LOGIC:
 * ----------------------
 * Buy Order (Bid) ──┐
 * ├──▶ Matching Engine ──▶ OrderMatchedEvent
 * Sell Order (Ask) ─┘
 *
 * PRICE-TIME PRIORITY:
 * --------------------
 * Orders are matched based on:
 * 1. Best price first (highest bid, lowest ask)
 * 2. If same price, earliest order wins (time priority)
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderMatchedEvent {

    private String eventId;
    private Instant timestamp;

    // The matched orders
    private Long buyOrderId;
    private Long sellOrderId;
    private Long buyUserId;
    private Long sellUserId;

    // Match details
    private String symbol;
    private Integer matchedQuantity;
    private BigDecimal matchPrice;
    private BigDecimal totalValue;

    // Latency metrics - how fast was the match?
    private Long matchLatencyMs;
}
