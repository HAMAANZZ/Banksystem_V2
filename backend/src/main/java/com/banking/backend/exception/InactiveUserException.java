package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class InactiveUserException extends BankingException {

    public InactiveUserException() {
        super(HttpStatus.FORBIDDEN, "Benutzerkonto ist nicht aktiv.");
    }
}
