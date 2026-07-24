package com.trading.platform.dto.portfolio;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PortfolioResponse {

    private Long id;
    private BigDecimal cashBalance;
    private BigDecimal holdingsValue;
    private BigDecimal totalValue;
    private List<PositionResponse> positions;
}
