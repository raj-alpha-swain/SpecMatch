package com.specmatch.insight.notification;

/** Kinds of in-app notifications. Producers arrive with bulk jobs (Day 4) and catalogue watch (Day 7). */
public enum NotificationType {
    BULK_JOB_COMPLETED,
    BULK_JOB_FAILED,
    STANDARD_REVISED,
    STANDARD_WITHDRAWN,
    AI_BUDGET_WARNING,
    SYSTEM
}
