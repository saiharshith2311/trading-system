package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an order request is invalid (e.g., missing price on limit order, 
 * or attempting to cancel a filled order).
 */
public class InvalidOrderException extends TradingException {
    public InvalidOrderException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
