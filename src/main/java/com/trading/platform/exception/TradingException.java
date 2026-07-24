package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Base exception for all business logic and trading failures.
 * Allows mapping specific exceptions to HTTP status codes.
 */
public abstract class TradingException extends RuntimeException {
    public TradingException(String message) {
        super(message);
    }
    public abstract HttpStatus getStatus();
}
