package com.trading.platform.service;

import com.trading.platform.dto.trade.TradeResponse;
import com.trading.platform.entity.Trade;
import com.trading.platform.entity.User;
import com.trading.platform.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TradeService {

    private final TradeRepository tradeRepository;

    @Transactional(readOnly = true)
    public List<TradeResponse> getUserTrades(User user) {
        return tradeRepository.findByUserInvolved(user).stream()
                .map(trade -> mapToResponse(trade, user))
                .collect(Collectors.toList());
    }

    private TradeResponse mapToResponse(Trade trade, User user) {
        boolean userIsBuyer = trade.getBuyOrder().getUser().getId().equals(user.getId());
        return TradeResponse.builder()
                .id(trade.getId())
                .symbol(trade.getSymbol())
                .quantity(trade.getQuantity())
                .price(trade.getPrice())
                .executedAt(trade.getExecutedAt())
                .side(userIsBuyer ? "BUY" : "SELL")
                .orderId(userIsBuyer ? trade.getBuyOrder().getId() : trade.getSellOrder().getId())
                .counterpartyOrderId(userIsBuyer ? trade.getSellOrder().getId() : trade.getBuyOrder().getId())
                .build();
    }
}
