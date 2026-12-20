package com.drivefleet.api.security;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * The single error body returned by the API (exception handler, 401 entry point, 403 handler).
 * {@code fieldErrors} is only present for request validation failures.
 */
@Setter
@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponseModel {

    private LocalDateTime timestamp = LocalDateTime.now();
    private int status;
    private String error;
    private String message;
    /** Kept for server-side logging only: never sent to clients (it reveals the API's internal paths). */
    @JsonIgnore
    private String path;
    private Map<String, String> fieldErrors;

    public ErrorResponseModel() {
    }

    public ErrorResponseModel(int status, String error, String message, String path) {
        this.status = status;
        this.error = error;
        this.message = message;
        this.path = path;
    }
}
