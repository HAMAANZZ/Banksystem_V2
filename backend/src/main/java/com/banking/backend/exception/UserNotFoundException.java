package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class UserNotFoundException extends BankingException {

    public UserNotFoundException() {
        super(HttpStatus.NOT_FOUND, "Benutzer wurde nicht gefunden.");
    }
}
