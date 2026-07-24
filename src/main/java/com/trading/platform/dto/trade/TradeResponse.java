package com.trading.platform.dto.trade;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
public class TradeResponse {
    private Long id;
    private String symbol;
    private Integer quantity;
    private BigDecimal price;
    private Instant executedAt;
    private String side;
    private Long orderId;
    private Long counterpartyOrderId;
}
