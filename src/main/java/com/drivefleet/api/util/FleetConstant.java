package com.drivefleet.api.util;

public final class FleetConstant {

    private FleetConstant() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static final String JWT_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";

    // JWT claims
    public static final String ISSUER = "drive-fleet";
    public static final String ROLES = "roles";
    public static final String CLAIM_USER_ID = "uid";
    public static final String CLAIM_COMPANY_ID = "cid";
    /** Only in driver-app tokens: the driver record of the signed-in user. */
    public static final String CLAIM_DRIVER_ID = "did";

    public static final String INVALID_JWT_TOKEN = "Invalid JWT token.";
    public static final String ERROR_WHILE_CHECKING_TOKEN_EXPIRATION = "Error while checking token expiration: {}";
    public static final String ERROR_GENERATING_JWT_TOKEN = "Error generating JWT token";
}
