package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an order cannot be found in the database.
 */
public class OrderNotFoundException extends TradingException {
    public OrderNotFoundException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
