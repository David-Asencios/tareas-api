package com.example.tareas.dto;

/**
 * Respuesta de /register y /login: {"token": "<jwt>"}.
 */
public record TokenResponse(String token) {
}
