package com.banking.backend.exception;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Objects;

// Protokolliert Fehler am REST-Endpunkt und erstellt die Antwort für den Client.
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BankingException.class)
    public @Nullable ResponseEntity<Object> handleBankingException(BankingException exception, WebRequest request) {
        return handleExceptionInternal(exception, exception.getMessage(), HttpHeaders.EMPTY, exception.getStatus(), request);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public @Nullable ResponseEntity<Object> handleResponseStatusException(
            ResponseStatusException exception, WebRequest request
    ) {
        String message = Objects.toString(exception.getReason(), "");
        return handleExceptionInternal(exception, message, exception.getHeaders(), exception.getStatusCode(), request);
    }

    @ExceptionHandler(Exception.class)
    public @Nullable ResponseEntity<Object> handleUnexpectedException(
            Exception exception, WebRequest request
    ) throws Exception {
        if (exception instanceof AccessDeniedException || exception instanceof AuthenticationException) {
            throw exception;
        }
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        String message = exception.getBindingResult().getAllErrors().stream()
                .map(ObjectError::getDefaultMessage)
                .filter(messageText -> messageText != null && !messageText.isBlank())
                .findFirst()
                .orElse("Ungültige Eingabe.");
        return handleExceptionInternal(exception, message, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        return handleExceptionInternal(exception, "Der Anfrageinhalt ist ungültig.", headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception exception, @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        String requestContext = "";
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, WebRequest.SCOPE_REQUEST);
        if (route != null && request instanceof ServletWebRequest servletRequest) {
            requestContext = " " + servletRequest.getRequest().getMethod() + " " + route;
        }

        Object responseBody = status.is5xxServerError() ? "Ein interner Serverfehler ist aufgetreten." : body;
        String message = responseBody instanceof String text ? text : null;
        BankingException.logFailure(exception, status, requestContext, message);
        return super.handleExceptionInternal(exception, responseBody, headers, status, request);
    }
}
