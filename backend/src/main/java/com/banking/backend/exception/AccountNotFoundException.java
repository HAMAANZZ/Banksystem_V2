package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class AccountNotFoundException extends BankingException {

    public AccountNotFoundException() {
        this("Konto wurde nicht gefunden.");
    }

    public AccountNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
