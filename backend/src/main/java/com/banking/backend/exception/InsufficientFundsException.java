package com.banking.backend.exception;

public final class InsufficientFundsException extends TransactionException {

    public InsufficientFundsException() {
        super("Nicht genügend Guthaben.");
    }
}
