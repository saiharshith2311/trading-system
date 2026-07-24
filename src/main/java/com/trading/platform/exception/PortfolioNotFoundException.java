package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a portfolio cannot be found in the database.
 */
public class PortfolioNotFoundException extends TradingException {
    public PortfolioNotFoundException(String message) {
        super(message);
    }
    
    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
