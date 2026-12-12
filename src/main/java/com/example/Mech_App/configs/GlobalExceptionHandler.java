package com.example.Mech_App.configs;
import org.springframework.dao.DataIntegrityViolationException;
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

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(CustomResponseStatusException.class)
    public ResponseEntity<ApiCustomResponse> handleException(CustomResponseStatusException ex) {
        ex.printStackTrace();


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
        ex.printStackTrace();
        ApiCustomResponse errorResponse = new ApiCustomResponse(
                Instant.now(),
                400,
                HttpStatus.valueOf(400).getReasonPhrase(),
                ex.getMessage());
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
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

}
