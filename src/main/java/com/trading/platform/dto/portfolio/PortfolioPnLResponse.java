package com.trading.platform.dto.portfolio;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class PortfolioPnLResponse {
    private BigDecimal cashBalance;
    private BigDecimal positionsMarketValue;
    private BigDecimal totalPortfolioValue;
    private BigDecimal unrealizedPnL;
    private BigDecimal initialBalance;
    private BigDecimal totalPnL;
    private List<PositionPnL> positions;

    @Data
    @Builder
    public static class PositionPnL {
        private String symbol;
        private Integer quantity;
        private BigDecimal averageCost;
        private BigDecimal currentPrice;
        private BigDecimal marketValue;
        private BigDecimal unrealizedPnL;
        private BigDecimal unrealizedPnLPercent;
    }
}
