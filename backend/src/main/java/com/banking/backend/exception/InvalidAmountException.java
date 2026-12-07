package com.banking.backend.exception;

public final class InvalidAmountException extends TransactionException {

    public InvalidAmountException(String message) {
        super(message);
    }
}
