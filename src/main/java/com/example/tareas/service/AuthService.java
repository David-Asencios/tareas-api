package com.example.tareas.service;

import com.example.tareas.dto.LoginRequest;
import com.example.tareas.dto.RegisterRequest;
import com.example.tareas.dto.TokenResponse;
import com.example.tareas.entity.User;
import com.example.tareas.exception.ApiException;
import com.example.tareas.repository.UserRepository;
import com.example.tareas.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public TokenResponse register(RegisterRequest request) {
        // Normalizamos el email para que "User@Mail.com" y "user@mail.com" sean el mismo usuario
        String email = normalizeEmail(request.email());

        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        // Nunca se guarda la contraseña en claro: BCrypt genera un hash con salt incluido
        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);

        return new TokenResponse(jwtService.generateToken(user.getEmail()));
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        // Mismo mensaje si el usuario no existe o si la contraseña no coincide:
        // así no revelamos qué emails están registrados
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        return new TokenResponse(jwtService.generateToken(user.getEmail()));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
