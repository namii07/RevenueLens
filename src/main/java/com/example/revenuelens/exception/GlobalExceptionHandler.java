package com.example.revenuelens.exception;

import com.example.revenuelens.dto.ApiErrorDTO;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Handle validation errors
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDTO> handleValidationException(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {

        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error ->
                        error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));

        return createErrorResponse(
                HttpStatus.BAD_REQUEST, message, request);
    }

    // Handle duplicate email registration
    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<ApiErrorDTO> handleDuplicateEmail(
            EmailAlreadyExistsException exception,
            HttpServletRequest request) {

        return createErrorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage(),
                request);
    }

    // Handle missing resources
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorDTO> handleResourceNotFound(
            ResourceNotFoundException exception,
            HttpServletRequest request) {

        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage(),
                request);
    }

    // Handle invalid requests
    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiErrorDTO> handleInvalidRequest(
            InvalidRequestException exception,
            HttpServletRequest request) {

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                exception.getMessage(),
                request);
    }

    // Handle database constraint violations cleanly
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorDTO> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            HttpServletRequest request) {

        Throwable root = exception.getMostSpecificCause();
        String raw = root != null && root.getMessage() != null
                ? root.getMessage()
                : (exception.getMessage() != null ? exception.getMessage() : "");
        String lower = raw.toLowerCase();

        logger.warn("Data integrity violation on {}: {}", request.getRequestURI(), raw);

        if (lower.contains("data too long") || lower.contains("data truncation")) {
            return createErrorResponse(
                    HttpStatus.BAD_REQUEST,
                    "One or more fields exceed the maximum allowed length.",
                    request);
        }
        if (lower.contains("cannot be null")) {
            return createErrorResponse(
                    HttpStatus.BAD_REQUEST,
                    "A required field was missing or invalid.",
                    request);
        }
        if (lower.contains("duplicate entry")) {
            return createErrorResponse(
                    HttpStatus.CONFLICT,
                    "A record with the same unique identifier already exists in this workspace.",
                    request);
        }
        if (lower.contains("foreign key") || lower.contains("cannot delete or update")) {
            return createErrorResponse(
                    HttpStatus.CONFLICT,
                    "This record is referenced by existing data and cannot be modified or removed.",
                    request);
        }

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "Operation conflicts with existing records or references.",
                request);
    }

    // Handle unexpected runtime errors
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiErrorDTO> handleRuntimeException(
            RuntimeException exception,
            HttpServletRequest request) {

        logger.error("Unhandled runtime exception on {}", request.getRequestURI(), exception);
        return createErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred",
                request);
    }

    // Handle ResponseStatusException for proper 401 responses
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<ApiErrorDTO> handleResponseStatusException(
            org.springframework.web.server.ResponseStatusException exception,
            HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        return createErrorResponse(status, exception.getReason(), request);
    }

    // Build a consistent error response
    private ResponseEntity<ApiErrorDTO> createErrorResponse(
            HttpStatus status,
            String message,
            HttpServletRequest request) {

        ApiErrorDTO error = new ApiErrorDTO(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );

        return ResponseEntity
                .status(status)
                .body(error);
    }
}
