package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when registering a user with an email that is already in use.
 */
public class EmailAlreadyRegisteredException extends TradingException {
    public EmailAlreadyRegisteredException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.CONFLICT;
    }
}
