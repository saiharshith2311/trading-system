package com.trading.platform.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * TRADE EXECUTED EVENT
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Published when a trade is finalized and portfolios are updated.
 * This is the FINAL event in the order lifecycle.
 *
 * COMPLETE ORDER LIFECYCLE:
 * -------------------------
 * 1. User clicks Buy ──▶ OrderPlacedEvent
 * 2. Engine matches ──▶ OrderMatchedEvent
 * 3. Trade settles ──▶ TradeExecutedEvent ◀── YOU ARE HERE
 *
 * WHAT HAPPENS AT EXECUTION:
 * --------------------------
 * - Buyer's cash balance decreases
 * - Buyer's stock holding increases
 * - Seller's cash balance increases
 * - Seller's stock holding decreases
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeExecutedEvent {

    private String eventId;
    private Instant timestamp;

    // Trade identification
    private Long tradeId;
    private Long buyOrderId;
    private Long sellOrderId;

    // Trade details
    private String symbol;
    private Integer quantity;
    private BigDecimal executionPrice;
    private BigDecimal totalValue;

    // Participants
    private Long buyerUserId;
    private Long sellerUserId;

    // Portfolio updates
    private BigDecimal buyerNewBalance;
    private BigDecimal sellerNewBalance;

    // Performance metrics
    private Long totalLatencyMs; // From order placed to trade executed
}
