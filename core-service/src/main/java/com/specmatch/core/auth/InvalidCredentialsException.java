package com.specmatch.core.auth;

import com.specmatch.core.common.exception.ApiException;
import org.springframework.http.HttpStatus;

/** Same message for "unknown email" and "wrong password", so the API does not reveal which accounts exist. */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect.");
    }
}
