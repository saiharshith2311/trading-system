package com.trading.platform.dto.market;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Stock price data for WebSocket streaming.
 * Now supports both real Yahoo Finance data and simulated prices.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class StockPrice {
    private String symbol;
    private double price;
    private double change;
    private double changePercent;
    private Instant timestamp;
}
