package com.specmatch.core.user;

/**
 * ADMIN   - manages the organization: members, analytics, AI budget, audit trail.
 * ANALYST - runs spec analyses and bulk tender jobs, gives feedback on recommendations.
 * VIEWER  - read-only: sees analyses and reports (e.g. a finance or audit reviewer).
 */
public enum UserRole {
    ADMIN,
    ANALYST,
    VIEWER
}
