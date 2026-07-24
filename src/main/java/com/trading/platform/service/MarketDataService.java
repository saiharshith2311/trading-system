package com.trading.platform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trading.platform.dto.market.StockPrice;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.math.BigDecimal;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * MARKET DATA SERVICE
 * ═══════════════════════════════════════════════════════════════════════════════
 * 
 * Handles real-time price streaming via WebSocket.
 * Now integrates with Yahoo Finance for REAL stock prices!
 * 
 * FEATURES:
 * 1. Real-time price updates every 5 seconds
 * 2. Uses Yahoo Finance API for actual NSE prices
 * 3. Falls back to simulated prices if API unavailable
 * 4. WebSocket broadcasting to all connected clients
 * 
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@Slf4j
@RequiredArgsConstructor
@EnableScheduling
public class MarketDataService {

    private final ObjectMapper objectMapper;
    private final YahooFinanceService yahooFinanceService;

    // Connected WebSocket sessions
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    // Current prices cache (for quick access)
    private final Map<String, Double> currentPrices = new ConcurrentHashMap<>();

    // Initialize with base prices (must match YahooFinanceService symbols)
    {
        currentPrices.put("RELIANCE", 2500.00);
        currentPrices.put("TCS", 3800.00);
        currentPrices.put("INFY", 1450.00);
        currentPrices.put("HDFC", 1650.00);
        currentPrices.put("ICICI", 980.00);
        currentPrices.put("BHARTIARTL", 850.00);
        currentPrices.put("ITC", 420.00);
        currentPrices.put("SBIN", 620.00);
        currentPrices.put("WIPRO", 480.00);
        currentPrices.put("LT", 3400.00);
    }

    /**
     * Add a new WebSocket session.
     */
    public void addSession(WebSocketSession session) {
        sessions.add(session);
        log.info("📡 New WebSocket connection: {}. Total connections: {}",
                session.getId(), sessions.size());

        // Send initial prices immediately
        sendInitialPrices(session);
    }

    /**
     * Remove a WebSocket session.
     */
    public void removeSession(WebSocketSession session) {
        sessions.remove(session);
        log.info("📡 WebSocket disconnected: {}. Total connections: {}",
                session.getId(), sessions.size());
    }

    /**
     * Get current price for a symbol.
     */
    public BigDecimal getCurrentPrice(String symbol) {
        Double price = currentPrices.get(symbol.toUpperCase());
        return price != null ? BigDecimal.valueOf(price) : BigDecimal.ZERO;
    }

    /**
     * Scheduled task: Fetch and broadcast prices every 5 seconds.
     * 
     * Using 5 seconds to respect Yahoo Finance rate limits.
     * In production, you'd use a paid API with higher limits.
     */
    @Scheduled(fixedRate = 30000) // Every 30 seconds (reduced to avoid Yahoo Finance rate limiting)
    public void fetchAndBroadcastPrices() {
        if (sessions.isEmpty()) {
            return; // No clients connected, skip
        }

        log.debug("📊 Fetching prices from Yahoo Finance...");

        // Fetch all prices from Yahoo Finance
        Map<String, StockPrice> prices = yahooFinanceService.getAllStockPrices();

        // Update cache and broadcast each price
        for (Map.Entry<String, StockPrice> entry : prices.entrySet()) {
            String symbol = entry.getKey();
            StockPrice stockPrice = entry.getValue();

            // Update local cache
            currentPrices.put(symbol, stockPrice.getPrice());

            // Broadcast to all clients
            broadcastPrice(stockPrice);
        }
    }

    /**
     * Send initial prices when a client connects.
     */
    private void sendInitialPrices(WebSocketSession session) {
        try {
            // Fetch current prices
            Map<String, StockPrice> prices = yahooFinanceService.getAllStockPrices();

            for (StockPrice price : prices.values()) {
                String message = objectMapper.writeValueAsString(price);
                session.sendMessage(new TextMessage(message));
            }

            log.info("📤 Sent initial prices to session: {}", session.getId());
        } catch (Exception e) {
            log.error("Failed to send initial prices: {}", e.getMessage());
        }
    }

    /**
     * Broadcast a price update to all connected clients.
     */
    private void broadcastPrice(StockPrice stockPrice) {
        try {
            String message = objectMapper.writeValueAsString(stockPrice);
            TextMessage textMessage = new TextMessage(message);

            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    try {
                        session.sendMessage(textMessage);
                    } catch (Exception e) {
                        log.error("Failed to send to session {}: {}",
                                session.getId(), e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to serialize price: {}", e.getMessage());
        }
    }

    /**
     * Get all available stock symbols.
     */
    public Set<String> getAvailableSymbols() {
        return yahooFinanceService.getAvailableSymbols();
    }
}
