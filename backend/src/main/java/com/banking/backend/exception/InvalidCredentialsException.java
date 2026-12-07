package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class InvalidCredentialsException extends BankingException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "Benutzername oder Passwort ist falsch.");
    }
}
