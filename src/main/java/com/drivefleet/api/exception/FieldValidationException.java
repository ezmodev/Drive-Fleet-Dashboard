package com.drivefleet.api.exception;

import lombok.Getter;

/** A business-rule violation on one request field; answered with 400 and a field error. */
@Getter
public class FieldValidationException extends ValidationException {

    /** Request field, e.g. "subscriptionExpirationDate". */
    private final String field;
    /** Translation key shown under the field, e.g. "VALIDATION.REQUIRED". */
    private final String messageKey;

    public FieldValidationException(String field, String messageKey, String message) {
        super(message);
        this.field = field;
        this.messageKey = messageKey;
    }
}
