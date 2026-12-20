package com.drivefleet.api.enums;

/** A DISABLED driver cannot sign in, and the app stops tracking at its next call (403 DRIVER_DISABLED). */
public enum DriverStatus {
    ACTIVE,
    DISABLED
}
