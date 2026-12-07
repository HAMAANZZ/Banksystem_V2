package com.banking.backend.exception;

public final class InvalidTransferException extends TransactionException {

    public InvalidTransferException(String message) {
        super(message);
    }
}
