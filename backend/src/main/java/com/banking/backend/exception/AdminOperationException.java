package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public final class AdminOperationException extends BankingException {

    public AdminOperationException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
