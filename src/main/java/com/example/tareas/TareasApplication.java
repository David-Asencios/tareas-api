package com.example.tareas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// Excluimos el usuario en memoria que Spring Boot crea por defecto:
// aquí la única forma de autenticarse es un JWT válido.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TareasApplication {

    public static void main(String[] args) {
        SpringApplication.run(TareasApplication.class, args);
    }
}
