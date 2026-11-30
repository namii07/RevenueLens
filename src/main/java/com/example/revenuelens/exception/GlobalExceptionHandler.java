
package com.example.revenuelens.exception;

import com.example.revenuelens.dto.ApiErrorDTO;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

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

    // Handle unexpected runtime errors
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiErrorDTO> handleRuntimeException(
            RuntimeException exception,
            HttpServletRequest request) {

        return createErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred",
                request);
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
