package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user attempts to access or modify an order belonging to another user.
 */
public class UnauthorizedOrderException extends TradingException {
    public UnauthorizedOrderException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
