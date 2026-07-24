package com.trading.platform.engine;

import com.trading.platform.entity.Order;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentSkipListMap;


@Slf4j
@Getter
public class OrderBook {

    private final String symbol;
    private final NavigableMap<BigDecimal, Queue<Order>> buyOrders = new ConcurrentSkipListMap<>(
            Comparator.reverseOrder());
    private final NavigableMap<BigDecimal, Queue<Order>> sellOrders = new ConcurrentSkipListMap<>();

    public OrderBook(String symbol) {
        this.symbol = symbol;
    }

    public void addBuyOrder(Order order) {
        buyOrders.computeIfAbsent(order.getPrice(), k -> new ConcurrentLinkedQueue<>())
                 .add(order);
        log.debug("Added BUY order: {} shares @ {} for {}",
                order.getQuantity(), order.getPrice(), symbol);
    }

    public void addSellOrder(Order order) {
       sellOrders.computeIfAbsent(order.getPrice(), k -> new ConcurrentLinkedQueue<>())
                  .add(order);
        log.debug("Added SELL order: {} shares @ {} for {}",
                order.getQuantity(), order.getPrice(), symbol);
    }

    public void removeOrder(Order order) {
        NavigableMap<BigDecimal, Queue<Order>> ordersMap = 
            order.getSide().name().equals("BUY") ? buyOrders : sellOrders;
        Queue<Order> ordersAtPrice = ordersMap.get(order.getPrice());
        if (ordersAtPrice != null) {
            ordersAtPrice.remove(order);
            if (ordersAtPrice.isEmpty()) {
                ordersMap.remove(order.getPrice(), ordersAtPrice);
            }
        }
    }

    public BigDecimal getBestBid() {
        return buyOrders.isEmpty() ? BigDecimal.ZERO : buyOrders.firstKey();
    }

    public BigDecimal getBestAsk() {
        return sellOrders.isEmpty() ? BigDecimal.ZERO : sellOrders.firstKey();
    }

    public Queue<Order> getBestBidOrders() {
        if (buyOrders.isEmpty()) {
            return new ConcurrentLinkedQueue<>();
        }
        return buyOrders.firstEntry().getValue();
    }

    public Queue<Order> getBestAskOrders() {
        if (sellOrders.isEmpty()) {
            return new ConcurrentLinkedQueue<>();
        }
        return sellOrders.firstEntry().getValue();
    }

    public boolean hasMatchingOrders() {
        if (buyOrders.isEmpty() || sellOrders.isEmpty()) {
            return false;
        }
        return getBestBid().compareTo(getBestAsk()) >= 0;
    }
}
