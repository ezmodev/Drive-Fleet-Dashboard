package com.drivefleet.api.exception;

import lombok.Getter;

/**
 * A value that must be unique across the whole system (e-mail, phone number, national ID) is already
 * used. Answered with 409 and a field error, so forms can show it under the right input.
 */
@Getter
public class DuplicateValueException extends ResourceExists {

    /** Request field the value came from, e.g. "nationalId". */
    private final String field;
    /** Translation key shown under the field, e.g. "VALIDATION.DUPLICATE_NATIONAL_ID". */
    private final String messageKey;

    public DuplicateValueException(String field, String messageKey, String message) {
        super(message);
        this.field = field;
        this.messageKey = messageKey;
    }
}
