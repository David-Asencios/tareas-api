package com.example.tareas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TareaRequest(

        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must have at most 150 characters")
        String title,

        @Size(max = 500, message = "description must have at most 500 characters")
        String description
) {
}
