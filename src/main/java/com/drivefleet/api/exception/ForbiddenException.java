package com.drivefleet.api.exception;

/** The caller is known but may not do this; answered with HTTP 403 and the given message code (e.g. DRIVER_DISABLED). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
