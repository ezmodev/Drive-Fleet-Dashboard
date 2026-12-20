package com.drivefleet.api.exception;

/**
 * The request is well formed but cannot be stored (e.g. OUTSIDE_SHIFT, UNKNOWN_SHIFT): HTTP 422 with the code as
 * message. The driver app drops such a write instead of sending it again.
 */
public class UnprocessableException extends RuntimeException {
    public UnprocessableException(String code) {
        super(code);
    }
}
