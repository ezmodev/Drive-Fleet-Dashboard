package com.drivefleet.api.model.usermanagement;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A new company signs up; the person becomes its first manager. */
public record RegisterCompanyRequest(
        @NotBlank @Size(max = 120) String companyName,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 200) String email,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,60}$", message = "VALIDATION.USERNAME") String username,
        @NotBlank @Size(min = 8, max = 100) String password,
        @Size(max = 30) String phone) {
}
