package com.trading.platform.service;

import com.trading.platform.dto.market.StockPrice;
import com.trading.platform.metrics.TradingMetrics;
import com.trading.platform.router.SmartOrderRouter;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import yahoofinance.Stock;
import yahoofinance.YahooFinance;
import yahoofinance.quotes.stock.StockQuote;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import org.springframework.data.redis.core.RedisTemplate;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * YAHOO FINANCE SERVICE - With Circuit Breaker Pattern
 * ═══════════════════════════════════════════════════════════════════════════════
 * 
 * Fetches REAL stock prices from Yahoo Finance API for Indian stocks (NSE).
 * 
 * KEY FEATURES:
 * 1. Real-time price fetching from Yahoo Finance
 * 2. Redis caching (Write-Through pattern)
 * 3. Circuit Breaker for fault tolerance
 * 4. Smart Order Router integration for latency detection
 * 5. Fallback to simulated prices if API fails
 * 
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "How do you handle external API failures?"
 * A: "We use Resilience4j Circuit Breaker. After 5 failures (50% threshold),
 * the circuit opens for 30 seconds. During this time, we use simulated
 * prices instead of hitting the failing API."
 * 
 * Q: "What are the circuit breaker states?"
 * A: "CLOSED (normal), OPEN (failing, using fallback), HALF-OPEN (testing)."
 * 
 * INDIAN STOCK SYMBOLS:
 * - Yahoo Finance uses ".NS" suffix for NSE stocks
 * - Example: RELIANCE → RELIANCE.NS
 * 
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@Slf4j
public class YahooFinanceService {

    // Redis template for distributed caching
    private final RedisTemplate<String, Object> redisTemplate;

    // Smart Order Router - for latency arbitrage detection
    private final SmartOrderRouter smartOrderRouter;

    // Trading metrics - for cache hit/miss monitoring
    private final TradingMetrics tradingMetrics;

    @Autowired
    @Lazy
    private YahooFinanceService self;

    public YahooFinanceService(RedisTemplate<String, Object> redisTemplate,
            SmartOrderRouter smartOrderRouter,
            TradingMetrics tradingMetrics) {
        this.redisTemplate = redisTemplate;
        this.smartOrderRouter = smartOrderRouter;
        this.tradingMetrics = tradingMetrics;
    }

    // Mapping: Internal symbol → Yahoo Finance symbol (NSE)
    private static final Map<String, String> SYMBOL_MAPPING = Map.ofEntries(
            Map.entry("RELIANCE", "RELIANCE.NS"),
            Map.entry("TCS", "TCS.NS"),
            Map.entry("INFY", "INFY.NS"),
            Map.entry("HDFC", "HDFCBANK.NS"),
            Map.entry("ICICI", "ICICIBANK.NS"),
            Map.entry("BHARTIARTL", "BHARTIARTL.NS"),
            Map.entry("ITC", "ITC.NS"),
            Map.entry("SBIN", "SBIN.NS"),
            Map.entry("WIPRO", "WIPRO.NS"),
            Map.entry("LT", "LT.NS"));

    // Base prices for fallback when API is unavailable
    private static final Map<String, Double> BASE_PRICES = Map.ofEntries(
            Map.entry("RELIANCE", 2500.0),
            Map.entry("TCS", 3800.0),
            Map.entry("INFY", 1450.0),
            Map.entry("HDFC", 1650.0),
            Map.entry("ICICI", 980.0),
            Map.entry("BHARTIARTL", 850.0),
            Map.entry("ITC", 420.0),
            Map.entry("SBIN", 620.0),
            Map.entry("WIPRO", 480.0),
            Map.entry("LT", 3400.0));

    /**
     * ═══════════════════════════════════════════════════════════════════════════════
     * GET STOCK PRICE - WITH REDIS CACHING (WRITE-THROUGH PATTERN)
     * ═══════════════════════════════════════════════════════════════════════════════
     * 
     * FLOW:
     * 1. Check Redis cache first (fast path)
     * 2. If cache hit → return immediately
     * 3. If cache miss → fetch from Yahoo Finance
     * 4. Write to Redis with 1 sec TTL (Write-Through!)
     * 5. If Redis fails → fallback to direct fetch (fault tolerance)
     * 
     * INTERVIEW TALKING POINTS:
     * - "We use Write-Through pattern to ensure cache is always fresh"
     * - "1 second TTL matches our price update frequency"
     * - "Graceful degradation if Redis is unavailable"
     * 
     * @param symbol Internal symbol (e.g., "RELIANCE")
     * @return StockPrice with real or simulated data
     */
    public StockPrice getStockPrice(String symbol) {
        String upperSymbol = symbol.toUpperCase();
        String cacheKey = "price:" + upperSymbol;

        // ─────────────────────────────────────────────────────────────────────────
        // STEP 1: Try Redis cache first (fast path)
        // ─────────────────────────────────────────────────────────────────────────
        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                log.debug("✅ CACHE HIT for {}", upperSymbol);
                tradingMetrics.recordCacheHit();
                return convertToStockPrice(cached, upperSymbol);
            }
            log.debug("❌ CACHE MISS for {}", upperSymbol);
            tradingMetrics.recordCacheMiss();
        } catch (Exception e) {
            // Redis is down - continue to fetch directly (fault tolerance!)
            log.warn("⚠️ Redis unavailable, falling back to direct fetch: {}", e.getMessage());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // STEP 2: Cache miss - Fetch from Yahoo Finance
        // ─────────────────────────────────────────────────────────────────────────
        try {
            StockPrice price = self.fetchFromYahooFinance(upperSymbol);
            if (price != null) {
                // ─────────────────────────────────────────────────────────────────
                // STEP 3: Write-Through - Store in Redis with 1 sec TTL
                // ─────────────────────────────────────────────────────────────────
                try {
                    redisTemplate.opsForValue().set(cacheKey, price, Duration.ofSeconds(1));
                    log.info("📝 Cached price for {}: ₹{} (TTL: 1s)", upperSymbol, price.getPrice());

                    // Update Smart Order Router with latest price timestamp
                    smartOrderRouter.recordPriceUpdate(upperSymbol);
                } catch (Exception e) {
                    // Redis write failed - log but continue (data still returned)
                    log.warn("⚠️ Failed to cache price in Redis: {}", e.getMessage());
                }
                return price;
            }
        } catch (Exception e) {
            log.warn("Failed to fetch from Yahoo Finance for {}: {}", upperSymbol, e.getMessage());
        }

        // ─────────────────────────────────────────────────────────────────────────
        // STEP 4: Fallback to simulated price (when all else fails)
        // Also cache simulated prices to demonstrate Redis working
        // ─────────────────────────────────────────────────────────────────────────
        StockPrice simulatedPrice = getSimulatedPrice(upperSymbol);
        try {
            redisTemplate.opsForValue().set(cacheKey, simulatedPrice, Duration.ofSeconds(1));
            log.info("📝 Cached SIMULATED price for {}: ₹{} (TTL: 1s)", upperSymbol, simulatedPrice.getPrice());
        } catch (Exception e) {
            log.warn("⚠️ Failed to cache simulated price: {}", e.getMessage());
        }
        return simulatedPrice;
    }

    /**
     * Convert cached object (may be LinkedHashMap from JSON) back to StockPrice.
     * 
     * WHY THIS IS NEEDED:
     * When Redis deserializes JSON, it may return a LinkedHashMap instead of
     * StockPrice.
     * This helper handles both cases for robustness.
     */
    @SuppressWarnings("unchecked")
    private StockPrice convertToStockPrice(Object cached, String symbol) {
        // Case 1: Already a StockPrice object
        if (cached instanceof StockPrice) {
            return (StockPrice) cached;
        }

        // Case 2: JSON deserialized as Map (LinkedHashMap)
        if (cached instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) cached;
            try {
                return StockPrice.builder()
                        .symbol((String) map.get("symbol"))
                        .price(((Number) map.get("price")).doubleValue())
                        .change(((Number) map.get("change")).doubleValue())
                        .changePercent(((Number) map.get("changePercent")).doubleValue())
                        .timestamp(Instant.parse((String) map.get("timestamp")))
                        .build();
            } catch (Exception e) {
                log.warn("Failed to convert cached map to StockPrice: {}", e.getMessage());
            }
        }

        // Fallback: Return simulated price
        log.warn("Unknown cached type for {}: {}", symbol, cached.getClass().getSimpleName());
        return getSimulatedPrice(symbol);
    }

    /**
     * Fetch all stock prices from Yahoo Finance.
     * 
     * @return Map of symbol to StockPrice
     */
    public Map<String, StockPrice> getAllStockPrices() {
        Map<String, StockPrice> prices = new HashMap<>();

        for (String symbol : SYMBOL_MAPPING.keySet()) {
            try {
                StockPrice price = getStockPrice(symbol);
                prices.put(symbol, price);
            } catch (Exception e) {
                log.warn("Error fetching price for {}: {}", symbol, e.getMessage());
                prices.put(symbol, getSimulatedPrice(symbol));
            }
        }

        return prices;
    }

    /**
     * Fetch price from Yahoo Finance API.
     * 
     * CIRCUIT BREAKER - Interview Talking Points:
     * ─────────────────────────────────────────────────────────────────────────
     * Q: "What happens when Yahoo Finance is down?"
     * A: "@CircuitBreaker monitors failures. After 5 failures (50% in window of
     * 10),
     * it 'opens' and all calls go to fallback for 30 seconds."
     * 
     * Q: "What are the circuit states?"
     * A: "CLOSED (normal), OPEN (failing → fallback), HALF-OPEN (testing recovery)"
     * 
     * Q: "Why not just retry?"
     * A: "Retries pile up requests to failing service. Circuit breaker
     * 'fails fast' and gives the service time to recover."
     * ─────────────────────────────────────────────────────────────────────────
     */
    @CircuitBreaker(name = "yahooFinance", fallbackMethod = "fetchFallback")
    public StockPrice fetchFromYahooFinance(String internalSymbol) throws IOException {
        String yahooSymbol = SYMBOL_MAPPING.get(internalSymbol);
        if (yahooSymbol == null) {
            log.warn("No Yahoo Finance mapping for symbol: {}", internalSymbol);
            return null;
        }

        Stock stock = YahooFinance.get(yahooSymbol);
        if (stock == null || stock.getQuote() == null) {
            log.warn("No data returned from Yahoo Finance for: {}", yahooSymbol);
            return null;
        }

        StockQuote quote = stock.getQuote();
        BigDecimal price = quote.getPrice();
        BigDecimal previousClose = quote.getPreviousClose();

        if (price == null) {
            return null;
        }

        // Calculate change and change percent
        double priceValue = price.doubleValue();
        double change = 0.0;
        double changePercent = 0.0;

        if (previousClose != null && previousClose.doubleValue() > 0) {
            change = priceValue - previousClose.doubleValue();
            changePercent = (change / previousClose.doubleValue()) * 100;
        }

        return StockPrice.builder()
                .symbol(internalSymbol)
                .price(round(priceValue))
                .change(round(change))
                .changePercent(round(changePercent))
                .timestamp(Instant.now())
                .build();
    }

    /**
     * Get simulated price (fallback when API is unavailable).
     */
    private StockPrice getSimulatedPrice(String symbol) {
        Double basePrice = BASE_PRICES.getOrDefault(symbol, 1000.0);

        // Add random fluctuation (-2% to +2%)
        double fluctuation = (Math.random() * 4 - 2) / 100;
        double price = basePrice * (1 + fluctuation);
        double change = price - basePrice;
        double changePercent = (change / basePrice) * 100;

        return StockPrice.builder()
                .symbol(symbol)
                .price(round(price))
                .change(round(change))
                .changePercent(round(changePercent))
                .timestamp(Instant.now())
                .build();
    }

    /**
     * Round to 2 decimal places.
     */
    private double round(double value) {
        return BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /**
     * Get all available symbols.
     */
    public Set<String> getAvailableSymbols() {
        return SYMBOL_MAPPING.keySet();
    }

    /**
     * CIRCUIT BREAKER FALLBACK METHOD
     * ─────────────────────────────────────────────────────────────────────────
     * Called automatically when:
     * 1. Yahoo Finance API fails (exception thrown)
     * 2. Circuit is OPEN (too many recent failures)
     * 
     * The fallback returns simulated prices so the app keeps working
     * even when Yahoo Finance is completely unavailable.
     * ─────────────────────────────────────────────────────────────────────────
     */
    public StockPrice fetchFallback(String internalSymbol, Throwable ex) {
        log.warn("🔌 Circuit Breaker activated for {}: {} - Using simulated price",
                internalSymbol, ex.getMessage());
        return getSimulatedPrice(internalSymbol);
    }
}
