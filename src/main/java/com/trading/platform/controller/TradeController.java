package com.trading.platform.controller;

import com.trading.platform.dto.trade.TradeResponse;
import com.trading.platform.entity.User;
import com.trading.platform.security.SecurityUtils;
import com.trading.platform.service.TradeService;
import com.trading.platform.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/trades")
@RequiredArgsConstructor
public class TradeController {

    private final TradeService tradeService;
    private final UserService userService;

    @GetMapping
    public ResponseEntity<List<TradeResponse>> getUserTrades() {
        User user = userService.findByEmail(SecurityUtils.getCurrentUserEmail());
        return ResponseEntity.ok(tradeService.getUserTrades(user));
    }
}
