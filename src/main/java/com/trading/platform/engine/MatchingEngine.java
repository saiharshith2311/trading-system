package com.trading.platform.engine;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.entity.OrderType;
import com.trading.platform.entity.Trade;
import com.trading.platform.entity.User;
import com.trading.platform.event.OrderEventProducer;
import com.trading.platform.event.OrderMatchedEvent;
import com.trading.platform.event.TradeExecutedEvent;
import com.trading.platform.repository.OrderRepository;
import com.trading.platform.repository.PortfolioRepository;
import com.trading.platform.repository.TradeRepository;
import com.trading.platform.service.TradeSettlementService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
@RequiredArgsConstructor
@Slf4j
public class MatchingEngine {
    private final OrderRepository orderRepository;
    private final TradeRepository tradeRepository;
    private final TradeSettlementService tradeSettlementService;
    private final OrderEventProducer orderEventProducer;
    private final PortfolioRepository portfolioRepository;
    private final Map<String, OrderBook> orderBooks = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ReentrantLock> symbolLocks = new ConcurrentHashMap<>();

    @PostConstruct
    public void rebuildOrderBooks() {
        List<OrderStatus> openStatuses = List.of(OrderStatus.PENDING, OrderStatus.PARTIALLY_FILLED);
        List<Order> openOrders = orderRepository.findByStatusIn(openStatuses);
        openOrders.sort(Comparator.comparing(Order::getCreatedAt));

        for (Order order : openOrders) {
            OrderBook orderBook = getOrderBook(order.getSymbol());
            if (order.getSide() == OrderSide.BUY) {
                orderBook.addBuyOrder(order);
            } else {
                orderBook.addSellOrder(order);
            }
        }
        log.info("Rebuilt in-memory order books with {} open orders", openOrders.size());
    }

    public OrderBook getOrderBook(String symbol) {
        return orderBooks.computeIfAbsent(symbol.toUpperCase(), OrderBook::new);
    }

    public void cancelOrder(Order order) {
        ReentrantLock lock = symbolLocks.computeIfAbsent(order.getSymbol(), k -> new ReentrantLock());
        lock.lock();
        try {
            getOrderBook(order.getSymbol()).removeOrder(order);
            log.info("Removed cancelled order #{} from in-memory order book for {}", order.getId(), order.getSymbol());
        } finally {
            lock.unlock();
        }
    }

    @Transactional
    public void submitOrder(Order order) {
        ReentrantLock lock = symbolLocks.computeIfAbsent(order.getSymbol(), k -> new ReentrantLock());
        lock.lock();
        try {
            log.info("Submitting order: {} {} {} @ {}",
                    order.getSide(), order.getQuantity(), order.getSymbol(), order.getPrice());
            OrderBook orderBook = getOrderBook(order.getSymbol());

            List<Trade> trades = new ArrayList<>();
            Set<Order> modifiedOrders = new HashSet<>();

            matchOrder(order, orderBook, trades, modifiedOrders);

            if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.PARTIALLY_FILLED) {
                if (order.getSide() == OrderSide.BUY) {
                    orderBook.addBuyOrder(order);
                } else {
                    orderBook.addSellOrder(order);
                }
            }
            modifiedOrders.add(order);

            if (!trades.isEmpty()) {
                tradeRepository.saveAll(trades);
                for (Trade trade : trades) {
                    tradeSettlementService.settleTrade(trade);
                    publishOrderMatchedEvent(trade);
                    publishTradeExecutedEvent(trade);
                }
            }
            if (!modifiedOrders.isEmpty()) {
                orderRepository.saveAll(modifiedOrders);
            }
        } finally {
            lock.unlock();
        }
    }

    private void publishOrderMatchedEvent(Trade trade) {
        try {
            BigDecimal totalValue = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
            long matchLatencyMs = 0L;
            if (trade.getBuyOrder().getCreatedAt() != null) {
                matchLatencyMs = java.time.Duration.between(trade.getBuyOrder().getCreatedAt(), Instant.now()).toMillis();
            }

            OrderMatchedEvent event = OrderMatchedEvent.builder()
                    .eventId(UUID.randomUUID().toString())
                    .timestamp(Instant.now())
                    .buyOrderId(trade.getBuyOrder().getId())
                    .sellOrderId(trade.getSellOrder().getId())
                    .buyUserId(trade.getBuyOrder().getUser().getId())
                    .sellUserId(trade.getSellOrder().getUser().getId())
                    .symbol(trade.getSymbol())
                    .matchedQuantity(trade.getQuantity())
                    .matchPrice(trade.getPrice())
                    .totalValue(totalValue)
                    .matchLatencyMs(matchLatencyMs)
                    .build();

            orderEventProducer.publishOrderMatched(event);
        } catch (Exception e) {
            log.error("Failed to publish OrderMatchedEvent: {}", e.getMessage());
        }
    }

    private void publishTradeExecutedEvent(Trade trade) {
        try {
            BigDecimal totalValue = trade.getPrice().multiply(BigDecimal.valueOf(trade.getQuantity()));
            User buyer = trade.getBuyOrder().getUser();
            User seller = trade.getSellOrder().getUser();

            BigDecimal buyerBalance = portfolioRepository.findByUser(buyer)
                    .map(p -> p.getCashBalance())
                    .orElse(BigDecimal.ZERO);
            BigDecimal sellerBalance = portfolioRepository.findByUser(seller)
                    .map(p -> p.getCashBalance())
                    .orElse(BigDecimal.ZERO);

            long totalLatencyMs = 0L;
            if (trade.getBuyOrder().getCreatedAt() != null) {
                totalLatencyMs = java.time.Duration.between(trade.getBuyOrder().getCreatedAt(), Instant.now()).toMillis();
            }

            TradeExecutedEvent event = TradeExecutedEvent.builder()
                    .eventId(UUID.randomUUID().toString())
                    .timestamp(Instant.now())
                    .tradeId(trade.getId())
                    .buyOrderId(trade.getBuyOrder().getId())
                    .sellOrderId(trade.getSellOrder().getId())
                    .symbol(trade.getSymbol())
                    .quantity(trade.getQuantity())
                    .executionPrice(trade.getPrice())
                    .totalValue(totalValue)
                    .buyerUserId(buyer.getId())
                    .sellerUserId(seller.getId())
                    .buyerNewBalance(buyerBalance)
                    .sellerNewBalance(sellerBalance)
                    .totalLatencyMs(totalLatencyMs)
                    .build();

            orderEventProducer.publishTradeExecuted(event);
        } catch (Exception e) {
            log.error("Failed to publish TradeExecutedEvent: {}", e.getMessage());
        }
    }

    private void matchOrder(Order incomingOrder, OrderBook orderBook, List<Trade> trades, Set<Order> modifiedOrders) {
        if (incomingOrder.getSide() == OrderSide.BUY) {
            matchBuyOrder(incomingOrder, orderBook, trades, modifiedOrders);
        } else {
            matchSellOrder(incomingOrder, orderBook, trades, modifiedOrders);
        }
    }

    private void matchBuyOrder(Order buyOrder, OrderBook orderBook, List<Trade> trades, Set<Order> modifiedOrders) {
        while (getRemainingQuantity(buyOrder) > 0 && !orderBook.getSellOrders().isEmpty()) {
            BigDecimal bestAsk = orderBook.getBestAsk();
            if (buyOrder.getOrderType() != OrderType.MARKET) {
                if (buyOrder.getPrice() == null || buyOrder.getPrice().compareTo(bestAsk) < 0) {
                    break;
                }
            }
            Order sellOrder = orderBook.getBestAskOrders().peek();
            executeTrade(buyOrder, sellOrder, bestAsk, orderBook, trades, modifiedOrders);
        }
        if (buyOrder.getOrderType() == OrderType.MARKET && getRemainingQuantity(buyOrder) > 0) {
            buyOrder.setStatus(OrderStatus.CANCELLED);
            log.info("Market buy order #{} remaining quantity {} cancelled due to lack of sell liquidity",
                    buyOrder.getId(), getRemainingQuantity(buyOrder));
        }
    }

    private void matchSellOrder(Order sellOrder, OrderBook orderBook, List<Trade> trades, Set<Order> modifiedOrders) {
        while (getRemainingQuantity(sellOrder) > 0 && !orderBook.getBuyOrders().isEmpty()) {
            BigDecimal bestBid = orderBook.getBestBid();
            if (sellOrder.getOrderType() != OrderType.MARKET) {
                if (sellOrder.getPrice() == null || sellOrder.getPrice().compareTo(bestBid) > 0) {
                    break;
                }
            }
            Order buyOrder = orderBook.getBestBidOrders().peek();
            executeTrade(buyOrder, sellOrder, bestBid, orderBook, trades, modifiedOrders);
        }
        if (sellOrder.getOrderType() == OrderType.MARKET && getRemainingQuantity(sellOrder) > 0) {
            sellOrder.setStatus(OrderStatus.CANCELLED);
            log.info("Market sell order #{} remaining quantity {} cancelled due to lack of buy liquidity",
                    sellOrder.getId(), getRemainingQuantity(sellOrder));
        }
    }

    private void executeTrade(Order buyOrder, Order sellOrder, BigDecimal price, OrderBook orderBook,
            List<Trade> trades, Set<Order> modifiedOrders) {
        int buyRemaining = getRemainingQuantity(buyOrder);
        int sellRemaining = getRemainingQuantity(sellOrder);
        int tradeQuantity = Math.min(buyRemaining, sellRemaining);
        log.info("Executing trade: {} shares of {} @ {}",
                tradeQuantity, buyOrder.getSymbol(), price);
        Trade trade = Trade.builder()
                .buyOrder(buyOrder)
                .sellOrder(sellOrder)
                .symbol(buyOrder.getSymbol())
                .quantity(tradeQuantity)
                .price(price)
                .executedAt(Instant.now())
                .build();
        trades.add(trade);

        applyFill(buyOrder, price, tradeQuantity);
        updateOrderStatus(buyOrder);
        modifiedOrders.add(buyOrder);

        applyFill(sellOrder, price, tradeQuantity);
        updateOrderStatus(sellOrder);
        modifiedOrders.add(sellOrder);

        if (sellOrder.getStatus() == OrderStatus.FILLED) {
            orderBook.removeOrder(sellOrder);
        }
        if (buyOrder.getStatus() == OrderStatus.FILLED) {
            orderBook.removeOrder(buyOrder);
        }

        log.info("Trade executed! Buy Order #{} ({}) matched with Sell Order #{} ({})",
                buyOrder.getId(), buyOrder.getStatus(),
                sellOrder.getId(), sellOrder.getStatus());
    }

    private void applyFill(Order order, BigDecimal fillPrice, int fillQuantity) {
        int previousFilled = order.getFilledQuantity();
        int newFilled = previousFilled + fillQuantity;

        if (previousFilled == 0) {
            order.setAveragePrice(fillPrice);
        } else {
            BigDecimal totalValue = order.getAveragePrice()
                    .multiply(BigDecimal.valueOf(previousFilled))
                    .add(fillPrice.multiply(BigDecimal.valueOf(fillQuantity)));
            order.setAveragePrice(totalValue.divide(BigDecimal.valueOf(newFilled), 4, RoundingMode.HALF_UP));
        }
        order.setFilledQuantity(newFilled);
    }

    private int getRemainingQuantity(Order order) {
        return order.getQuantity() - order.getFilledQuantity();
    }

    private void updateOrderStatus(Order order) {
        if (order.getFilledQuantity() >= order.getQuantity()) {
            order.setStatus(OrderStatus.FILLED);
        } else if (order.getFilledQuantity() > 0) {
            order.setStatus(OrderStatus.PARTIALLY_FILLED);
        }
    }
}
