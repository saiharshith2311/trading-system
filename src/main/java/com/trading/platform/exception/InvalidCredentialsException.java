package com.trading.platform.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends TradingException {
    public InvalidCredentialsException(String message) {
        super(message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.UNAUTHORIZED;
    }
}
