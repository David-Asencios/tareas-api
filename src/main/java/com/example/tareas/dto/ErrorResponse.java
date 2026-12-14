package com.example.tareas.dto;

/**
 * Formato único de error de la API: {"message": "..."}.
 */
public record ErrorResponse(String message) {
}
