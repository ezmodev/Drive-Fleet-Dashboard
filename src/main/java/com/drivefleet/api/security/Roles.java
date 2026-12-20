package com.drivefleet.api.security;

/**
 * Role names as stored in the ROLE table (authorities are prefixed with "ROLE_").
 * ADMIN is the platform administrator; MANAGER runs one company's fleet; DRIVER only uses the driver app.
 */
public final class Roles {

    public static final String ADMIN = "ADMIN";
    public static final String MANAGER = "MANAGER";
    public static final String DRIVER = "DRIVER";

    /** Roles that may use the manager dashboard. */
    public static final java.util.Set<String> DASHBOARD = java.util.Set.of(ADMIN, MANAGER);

    private Roles() {
    }
}
