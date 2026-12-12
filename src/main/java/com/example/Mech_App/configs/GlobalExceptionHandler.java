package com.example.Mech_App.configs;
import org.springframework.dao.DataIntegrityViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;
import java.time.Instant;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(CustomResponseStatusException.class)
    public ResponseEntity<ApiCustomResponse> handleException(CustomResponseStatusException ex) {
        log.debug("Request rejected: {} {}", ex.getStatus(), ex.getCustomMessage());


        ApiCustomResponse errorResponse = new ApiCustomResponse(
                Instant.now(),
                ex.getStatus().value(),
                HttpStatus.valueOf(ex.getStatus().value()).getReasonPhrase(),
                ex.getCustomMessage()
        );
        return new ResponseEntity<>(errorResponse, ex.getStatus());
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ApiCustomResponse> handleIOException(IOException ex) {
        log.error("I/O error", ex);
        ApiCustomResponse errorResponse = new ApiCustomResponse(
                Instant.now(),
                500,
                HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
                "A apărut o eroare la citirea sau scrierea fișierului.");
        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiCustomResponse> handleAccessDenied(AccessDeniedException ex) {
        ApiCustomResponse errorResponse = new ApiCustomResponse(
                Instant.now(),
                403,
                HttpStatus.FORBIDDEN.getReasonPhrase(),
                "You do not have access to this resource.");
        return new ResponseEntity<>(errorResponse, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiCustomResponse> handleValidation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .distinct()
                .collect(Collectors.joining(" "));
        return new ResponseEntity<>(new ApiCustomResponse(Instant.now(), 400,
                HttpStatus.BAD_REQUEST.getReasonPhrase(), details), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiCustomResponse> handleNotReadable(HttpMessageNotReadableException ex) {
        return new ResponseEntity<>(new ApiCustomResponse(Instant.now(), 400,
                HttpStatus.BAD_REQUEST.getReasonPhrase(), "Datele trimise nu au un format valid."), HttpStatus.BAD_REQUEST);
    }

    /** Unique-constraint races (two requests with the same plate/VIN/phone at the same time). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiCustomResponse> handleIntegrity(DataIntegrityViolationException ex) {
        return new ResponseEntity<>(new ApiCustomResponse(Instant.now(), 409,
                HttpStatus.CONFLICT.getReasonPhrase(), "Datele intră în conflict cu o înregistrare existentă (valoare duplicată)."), HttpStatus.CONFLICT);
    }

    /** Anything unexpected: log it, never send internals (stack traces, SQL, paths) to the client. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiCustomResponse> handleUnexpected(Exception ex) throws Exception {
        if (ex instanceof org.springframework.web.ErrorResponse
                || ex instanceof org.springframework.beans.TypeMismatchException) {
            throw ex; // 400/404/405/415/... keep Spring's own status
        }
        log.error("Unexpected error", ex);
        return new ResponseEntity<>(new ApiCustomResponse(Instant.now(), 500,
                HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(), "A apărut o eroare neașteptată."), HttpStatus.INTERNAL_SERVER_ERROR);
    }

}
