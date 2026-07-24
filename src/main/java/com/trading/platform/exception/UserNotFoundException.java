package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user account cannot be found in the database.
 */
public class UserNotFoundException extends TradingException {
    public UserNotFoundException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
