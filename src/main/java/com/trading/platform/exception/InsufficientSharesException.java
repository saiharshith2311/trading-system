package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user has insufficient shares to place a sell order.
 */
public class InsufficientSharesException extends TradingException {
    public InsufficientSharesException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
