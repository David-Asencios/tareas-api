package com.example.tareas.dto;

/**
 * Respuesta de una tarea: {"id", "title", "description"}.
 */
public record TareaResponse(Long id, String title, String description) {
}
