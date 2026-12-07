package com.banking.backend.exception;

import org.springframework.http.HttpStatus;

public abstract class TransactionException extends BankingException {

    protected TransactionException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
