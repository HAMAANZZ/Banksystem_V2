package com.banking.backend.exception;

import com.banking.backend.logging.AppLogger;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

// Gemeinsame Basis für Fachfehler und deren Protokollierung.
public abstract class BankingException extends RuntimeException {

    private final HttpStatus status;

    protected BankingException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    static void logFailure(
            Exception exception, HttpStatusCode status, String requestContext, @Nullable String message
    ) {
        String entry = "HTTP " + status.value() + " " + exception.getClass().getSimpleName() + requestContext;
        if (message != null && !message.isBlank()) {
            entry += " - " + message;
        }

        if (status.is5xxServerError()) {
            AppLogger.error(entry, exception);
        } else {
            AppLogger.warn(entry);
        }
    }
}
