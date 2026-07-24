package com.trading.platform.websocket;

import com.trading.platform.service.MarketDataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@RequiredArgsConstructor
@Slf4j
public class PriceStreamHandler extends TextWebSocketHandler {
    private final MarketDataService marketDataService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("Connection established:{}", session.getId());
        marketDataService.addSession(session);
    }
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message){
        log.debug("Received message from {}: {}", session.getId(), message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status){
        log.info("Connection closed:{} with status:{}", session.getId(), status);
        marketDataService.removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.error("WebSocket error for session {}: {}", session.getId(), exception.getMessage());
        marketDataService.removeSession(session);
    }






}
