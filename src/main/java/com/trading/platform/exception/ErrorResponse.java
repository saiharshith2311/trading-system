package com.trading.platform.exception;

import lombok.Builder;
import lombok.Data;
import java.time.Instant;

/**
 * Standard structure for HTTP error responses.
 */
@Data
@Builder
public class ErrorResponse {
    private String error;
    private String message;
    private Instant timestamp;
    private String path;
}
