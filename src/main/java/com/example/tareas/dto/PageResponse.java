package com.example.tareas.dto;

import java.util.List;

/**
 * Sobre de paginación: {"data": [...], "page": 1, "limit": 10, "total": 2}.
 * "page" y "limit" son los que pidió el cliente (page empieza en 1).
 */
public record PageResponse(List<TareaResponse> data, int page, int limit, long total) {
}
