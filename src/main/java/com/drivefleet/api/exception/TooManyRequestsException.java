package com.drivefleet.api.exception;

/** Too many requests from one client in a short time: answered with HTTP 429 and the given message code. */
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
