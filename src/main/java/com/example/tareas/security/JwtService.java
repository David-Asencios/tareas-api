package com.example.tareas.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Genera y valida los JWT de la API (firma HS256).
 * El token no guarda roles ni datos sensibles: solo el email del usuario (claim "sub").
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.expiration-ms}") long expirationMs) {
        // HS256 exige una clave de al menos 256 bits (32 caracteres).
        // Si el secreto es más corto, la app falla al arrancar: es un error de configuración, no de runtime.
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    /**
     * Genera el token: subject = email, emitido ahora y con vencimiento configurable.
     * La firma con {@code key} permite después detectar cualquier manipulación del contenido.
     */
    public String generateToken(String email) {
        Date now = new Date();
        return Jwts.builder()
                .subject(email)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                // Algoritmo explícito: si no se indica, jjwt elige HS384/HS512 según el tamaño de la clave
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Devuelve el email del token validando firma y expiración.
     * Si el token fue alterado, está expirado o mal formado, jjwt lanza JwtException
     * y el filtro deja la petición sin autenticar (el entry point responde 401).
     */
    public String extractEmail(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
