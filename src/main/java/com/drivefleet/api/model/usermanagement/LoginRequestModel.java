package com.drivefleet.api.model.usermanagement;

import jakarta.validation.constraints.NotBlank;

/**
 * {@code username} accepts either the username or the email address.
 */
public record LoginRequestModel(
        @NotBlank(message = "Username is required") String username,
        @NotBlank(message = "Password is required") String password) {
}
