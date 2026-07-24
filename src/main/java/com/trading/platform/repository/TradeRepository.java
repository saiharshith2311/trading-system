package com.trading.platform.repository;

import com.trading.platform.entity.Order;
import com.trading.platform.entity.Trade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByBuyOrder(Order buyOrder);
    List<Trade> findBySellOrder(Order sellOrder);

    List<Trade> findBySymbolOrderByExecutedAtDesc(String symbol);

    @Query("SELECT t FROM Trade t WHERE t.buyOrder.user = :user OR t.sellOrder.user = :user ORDER BY t.executedAt DESC")
    List<Trade> findByUserInvolved(@Param("user") com.trading.platform.entity.User user);
}
