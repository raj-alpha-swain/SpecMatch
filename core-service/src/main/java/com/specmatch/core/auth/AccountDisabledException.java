package com.specmatch.core.auth;

import com.specmatch.core.common.exception.ApiException;
import org.springframework.http.HttpStatus;

public class AccountDisabledException extends ApiException {

    public AccountDisabledException() {
        super(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "This account has been disabled. Contact your administrator.");
    }
}
