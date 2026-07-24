package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user has insufficient cash balance to place a buy order.
 */
public class InsufficientFundsException extends TradingException {
    public InsufficientFundsException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
