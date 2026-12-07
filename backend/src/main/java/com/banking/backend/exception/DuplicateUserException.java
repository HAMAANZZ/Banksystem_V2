package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class DuplicateUserException extends BankingException {

    public DuplicateUserException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
