package com.trading.platform.dto.order;

import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.entity.OrderType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder

public class OrderResponse {
    private Long id;
    private String symbol;
    private OrderSide side;
    private OrderType orderType;
    private Integer quantity;
    private BigDecimal price;
    private Integer filledQuantity;
    private BigDecimal averagePrice;
    private OrderStatus status;
    private Instant createdAt;


}
