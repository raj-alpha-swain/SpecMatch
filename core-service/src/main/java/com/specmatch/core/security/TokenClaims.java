package com.specmatch.core.security;

/** Custom JWT claim names shared by every SpecMatch service. Keep in sync with insight-service and realtime-gateway. */
public final class TokenClaims {

    public static final String ORGANIZATION_ID = "org";
    public static final String ROLE = "role";
    public static final String NAME = "name";
    public static final String TOKEN_TYPE = "typ";

    public static final String TOKEN_TYPE_ACCESS = "access";

    private TokenClaims() {
    }
}
