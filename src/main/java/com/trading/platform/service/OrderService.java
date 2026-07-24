package com.trading.platform.service;

import com.trading.platform.dto.order.OrderRequest;
import com.trading.platform.dto.order.OrderResponse;
import com.trading.platform.engine.MatchingEngine;
import com.trading.platform.engine.OrderBook;
import com.trading.platform.entity.*;
import com.trading.platform.event.*;
import com.trading.platform.metrics.TradingMetrics;
import com.trading.platform.repository.OrderRepository;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.PositionRepository;
import com.trading.platform.router.SmartOrderRouter;
import com.trading.platform.exception.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * ORDER SERVICE
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * Handles order lifecycle: placement, validation, matching, and cancellation.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * Q: "Walk me through what happens when a user places an order?"
 * A: "1. Validate user has sufficient funds/shares
 * 2. Smart Order Router checks for latency arbitrage
 * 3. Save order to database
 * 4. Submit to Matching Engine for execution
 * 5. Publish Kafka event for async processing
 * 6. Return response to user"
 *
 * Q: "How do you ensure data consistency?"
 * A: "We use @Transactional - if matching fails, the entire operation
 * rolls back. Database is source of truth, Kafka is for downstream."
 *
 * Q: "What if Kafka is down?"
 * A: "Order still succeeds - Kafka is fire-and-forget for analytics.
 * The user's order is in the database and matched synchronously."
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final PortfolioRepository portfolioRepository;
    private final PositionRepository positionRepository;
    private final MatchingEngine matchingEngine;

    // NEW: Kafka event producer for async processing
    private final OrderEventProducer orderEventProducer;

    // NEW: Smart Order Router for latency arbitrage detection
    private final SmartOrderRouter smartOrderRouter;

    // NEW: Metrics for monitoring
    private final TradingMetrics tradingMetrics;

    @Value("${trading.reject-arbitrage-orders:false}")
    private boolean rejectArbitrageOrders;

    /**
     * Place a new order with full integration:
     * - Smart Order Router analysis
     * - Matching Engine execution
     * - Kafka event publishing
     * - Metrics recording
     */
    @Transactional
    public OrderResponse placeOrder(OrderRequest request, User user) {
        long startTime = System.currentTimeMillis();

        log.info("📈 Placing {} {} order for {} shares of {} @ ₹{} for user {}",
                request.getOrderType(), request.getSide(),
                request.getQuantity(), request.getSymbol(),
                request.getPrice(), user.getEmail());

        // ─────────────────────────────────────────────────────────────────
        // STEP 1: Smart Order Router - Detect latency arbitrage
        // ─────────────────────────────────────────────────────────────────
        SmartOrderRouter.OrderAnalysis analysis = smartOrderRouter.analyzeOrder(request);
        if (analysis.isPotentialArbitrage()) {
            log.warn("⚠️ Potential arbitrage detected for order: {}", analysis.getReason());
            if (rejectArbitrageOrders) {
                tradingMetrics.recordOrderRejected();
                throw new InvalidOrderException("Order rejected: " + analysis.getReason());
            }
        }

        // ─────────────────────────────────────────────────────────────────
        // STEP 2: Validate order (sufficient funds/shares)
        // ─────────────────────────────────────────────────────────────────
        Portfolio portfolio = portfolioRepository.findByUser(user)
                .orElseThrow(() -> new PortfolioNotFoundException("Portfolio not found"));
        validateOrder(request, portfolio);

        // ─────────────────────────────────────────────────────────────────
        // STEP 3: Create and save order to database
        // ─────────────────────────────────────────────────────────────────
        Order order = new Order();
        order.setUser(user);
        order.setSymbol(request.getSymbol().toUpperCase());
        order.setSide(request.getSide());
        order.setOrderType(request.getOrderType());
        order.setQuantity(request.getQuantity());
        order.setPrice(request.getPrice());
        order.setFilledQuantity(0);
        order.setStatus(OrderStatus.PENDING);
        order.setCreatedAt(Instant.now());

        Order savedOrder = orderRepository.save(order);
        log.info("💾 Order #{} saved with status {}", savedOrder.getId(), savedOrder.getStatus());

        // Record metric
        tradingMetrics.recordOrderPlaced();

        // ─────────────────────────────────────────────────────────────────
        // STEP 4: Submit to Matching Engine (timer for Prometheus matching latency)
        // ─────────────────────────────────────────────────────────────────
        long matchStart = System.currentTimeMillis();
        matchingEngine.submitOrder(savedOrder);
        tradingMetrics.recordOrderMatchingDuration(System.currentTimeMillis() - matchStart);

        // Reload order to get updated status after matching
        Order matchedOrder = orderRepository.findById(savedOrder.getId()).orElse(savedOrder);
        log.info("✅ Order #{} final status: {}", matchedOrder.getId(), matchedOrder.getStatus());

        if (matchedOrder.getStatus() == OrderStatus.FILLED) {
            tradingMetrics.recordOrderMatched();
        }

        // ─────────────────────────────────────────────────────────────────
        // STEP 5: Publish Kafka event for async processing
        // ─────────────────────────────────────────────────────────────────
        publishOrderPlacedEvent(matchedOrder, analysis);

        // Record end-to-end placement latency
        long latencyMs = System.currentTimeMillis() - startTime;
        tradingMetrics.recordOrderPlacementDuration(latencyMs);
        log.info("⏱️ Order placement completed in {}ms", latencyMs);

        return mapToOrderResponse(matchedOrder);
    }

    /**
     * Publish OrderPlacedEvent to Kafka for downstream consumers.
     */
    private void publishOrderPlacedEvent(Order order, SmartOrderRouter.OrderAnalysis analysis) {
        try {
            BigDecimal totalValue = order.getPrice() != null
                    ? order.getPrice().multiply(BigDecimal.valueOf(order.getQuantity()))
                    : BigDecimal.ZERO;

            OrderPlacedEvent event = OrderPlacedEvent.builder()
                    .eventId(UUID.randomUUID().toString())
                    .timestamp(Instant.now())
                    .orderId(order.getId())
                    .userId(order.getUser().getId())
                    .symbol(order.getSymbol())
                    .orderType(order.getOrderType().name())
                    .orderSide(order.getSide().name())
                    .quantity(order.getQuantity())
                    .price(order.getPrice())
                    .totalValue(totalValue)
                    .priceTimestamp(analysis.getLastPriceUpdate())
                    .latencyMs(analysis.getLatencyMs())
                    .build();

            orderEventProducer.publishOrderPlaced(event);

        } catch (Exception e) {
            // Don't fail the order if Kafka publish fails
            log.error("Failed to publish OrderPlacedEvent to Kafka: {}", e.getMessage());
        }
    }

    private void validateOrder(OrderRequest request, Portfolio portfolio) {
        if (request.getSide() == OrderSide.BUY)
            validateBuyOrder(request, portfolio);
        else
            validateSellOrder(request, portfolio);
    }

    private void validateBuyOrder(OrderRequest request, Portfolio portfolio) {
        BigDecimal estPrice = BigDecimal.ZERO;
        if (request.getOrderType() == OrderType.LIMIT) {
            BigDecimal price = request.getPrice();
            if (price == null) {
                tradingMetrics.recordOrderRejected();
                throw new InvalidOrderException("Limit price is required");
            }
            estPrice = price;
        } else {
            // For Market order, use the best ask in the order book
            OrderBook orderBook = matchingEngine.getOrderBook(request.getSymbol());
            estPrice = orderBook.getBestAsk();
            if (estPrice.compareTo(BigDecimal.ZERO) == 0) {
                tradingMetrics.recordOrderRejected();
                throw new InvalidOrderException("Cannot place market buy order: No sell liquidity available in the order book");
            }
        }

        BigDecimal requiredAmount = estPrice.multiply(BigDecimal.valueOf(request.getQuantity()));
        if (portfolio.getCashBalance().compareTo(requiredAmount) < 0) {
            tradingMetrics.recordOrderRejected();
            throw new InsufficientFundsException(String.format(
                    "Insufficient funds. Required (estimated): ₹%.2f, Available: ₹%.2f",
                    requiredAmount, portfolio.getCashBalance()));
        }
    }

    private void validateSellOrder(OrderRequest request, Portfolio portfolio) {
        Position position = positionRepository.findByPortfolioAndSymbol(portfolio, request.getSymbol().toUpperCase())
                .orElseThrow(() -> {
                    tradingMetrics.recordOrderRejected();
                    return new InsufficientSharesException("You don't own shares of " + request.getSymbol());
                });
        if (position.getQuantity() < request.getQuantity()) {
            tradingMetrics.recordOrderRejected();
            throw new InsufficientSharesException(String.format(
                    "Insufficient shares. Required: %d, You have: %d",
                    request.getQuantity(), position.getQuantity()));
        }
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId, User user) {
        log.info("❌ Cancelling order {} for user {}", orderId, user.getEmail());

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found"));

        if (!order.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedOrderException("Order does not belong to this user");
        }

        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.PARTIALLY_FILLED) {
            throw new InvalidOrderException("Order cannot be cancelled. Status: " + order.getStatus());
        }

        matchingEngine.cancelOrder(order);

        order.setStatus(OrderStatus.CANCELLED);
        order.setUpdatedAt(Instant.now());
        Order savedOrder = orderRepository.save(order);

        tradingMetrics.recordOrderCancelled();
        log.info("✅ Order {} cancelled", orderId);

        return mapToOrderResponse(savedOrder);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders(User user) {
        List<Order> orders = orderRepository.findByUserOrderByCreatedAtDesc(user);
        return orders.stream().map(this::mapToOrderResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orderId, User user) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found"));
        if (!order.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedOrderException("Order does not belong to this user");
        }
        return mapToOrderResponse(order);
    }

    @Transactional(readOnly = true)
    public List<Order> getPendingOrders(String symbol, OrderSide orderSide) {
        return orderRepository.findBySymbolAndStatusAndSide(symbol, OrderStatus.PENDING, orderSide);
    }

    private OrderResponse mapToOrderResponse(Order order) {
        return OrderResponse.builder()
                .id(order.getId())
                .symbol(order.getSymbol())
                .side(order.getSide())
                .orderType(order.getOrderType())
                .quantity(order.getQuantity())
                .price(order.getPrice())
                .filledQuantity(order.getFilledQuantity())
                .averagePrice(order.getAveragePrice())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
