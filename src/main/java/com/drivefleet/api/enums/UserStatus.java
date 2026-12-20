package com.drivefleet.api.enums;

public enum UserStatus {
    /** Created with a temporary password; must set their own password at first login. */
    NEW_REGISTER,
    ACTIVE,
    INACTIVE,
    /**
     * Locked by an administrator (until they unlock it). Wrong passwords no longer set this: they lock the account
     * for a while instead (Users.lockedUntil, see LoginAttempts), so nobody can lock someone out for good.
     */
    LOCKED;

    /** Accounts that may sign in (a NEW_REGISTER user may only change their password). */
    public boolean canSignIn() {
        return this == ACTIVE || this == NEW_REGISTER;
    }
}
