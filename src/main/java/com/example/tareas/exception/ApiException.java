package com.example.tareas.exception;

import org.springframework.http.HttpStatus;

/**
 * Excepción de negocio con el status HTTP que debe devolverse.
 * Evita crear una clase distinta por cada tipo de error (404, 403, 409...).
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
