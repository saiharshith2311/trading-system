package com.trading.platform.dto.portfolio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PositionResponse {
    private String symbol;
    private Integer quantity;
    private BigDecimal averageCost;
    private BigDecimal currentPrice;     // Live price (we'll add later)
    private BigDecimal marketValue;      // quantity * currentPrice
    private BigDecimal profitLoss;       // marketValue - (quantity * averageCost)
    private BigDecimal profitLossPercent;
}
