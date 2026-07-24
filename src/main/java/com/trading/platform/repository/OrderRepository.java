package com.trading.platform.repository;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.OrderSide;
import com.trading.platform.entity.OrderStatus;
import com.trading.platform.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;


@Repository

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByUser(User user);
    List<Order> findByStatus(OrderStatus status);
    List<Order> findBySymbolAndStatus(String symbol, OrderStatus status);

    List<Order> findByUserOrderByCreatedAtDesc(User user);
    List<Order> findBySymbolAndStatusAndSide(String symbol, OrderStatus status, OrderSide side);

    List<Order> findByStatusIn(List<OrderStatus> statuses);
}
