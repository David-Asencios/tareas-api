package com.example.tareas;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración del flujo completo con MockMvc.
 * Usan H2 en memoria (perfil "test"), así que no necesitan MySQL ni Docker.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TareasApiIntegrationTest {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Autowired
    private MockMvc mockMvc;

    // ---------------------------------------------------------------- helpers

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@test.com";
    }

    private MvcResult register(String email) throws Exception {
        return mockMvc.perform(post("/register")
                        .contentType(JSON)
                        .content("""
                                {"name":"Usuario","email":"%s","password":"secreto123"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
    }

    private String registerAndGetToken(String email) throws Exception {
        return tokenOf(register(email));
    }

    private String tokenOf(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.token");
    }

    private long createTarea(String token, String title, String description) throws Exception {
        String body = description == null
                ? """
                {"title":"%s"}""".formatted(title)
                : """
                {"title":"%s","description":"%s"}""".formatted(title, description);

        MvcResult result = mockMvc.perform(post("/tareas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value(title))
                .andReturn();

        Number id = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
        return id.longValue();
    }

    // ------------------------------------------------------------ auth tests

    @Test
    void registroYLoginDevuelvenUnJwtValido() throws Exception {
        String email = uniqueEmail("auth");

        MvcResult registro = register(email);

        // Un JWT tiene tres partes: header.payload.signature
        String token = tokenOf(registro);
        assertThat(token.split("\\.")).hasSize(3);

        mockMvc.perform(post("/register")
                        .contentType(JSON)
                        .content("""
                                {"name":"Usuario","email":"%s","password":"secreto123"}
                                """.formatted(email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email already registered"));

        mockMvc.perform(post("/login")
                        .contentType(JSON)
                        .content("""
                                {"email":"%s","password":"secreto123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(post("/login")
                        .contentType(JSON)
                        .content("""
                                {"email":"%s","password":"incorrecta"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void registroConDatosInvalidosDevuelve400() throws Exception {
        mockMvc.perform(post("/register")
                        .contentType(JSON)
                        .content("""
                                {"name":"","email":"no-es-un-email","password":"123"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void sinTokenLosEndpointsDeTareasDevuelven401() throws Exception {
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/tareas"),
                post("/tareas").contentType(JSON).content("{\"title\":\"x\"}"),
                put("/tareas/1").contentType(JSON).content("{\"title\":\"x\"}"),
                delete("/tareas/1"));

        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Unauthorized"));
        }

        // Token basura y token con firma alterada: también 401
        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer esto.no.es.un.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Unauthorized"));

        String token = registerAndGetToken(uniqueEmail("tampered"));
        String alterado = token.substring(0, token.length() - 3) + "abc";
        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer " + alterado))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Unauthorized"));
    }

    // ------------------------------------------------------------ CRUD tests

    @Test
    void flujoCrudCompletoDeUnaTarea() throws Exception {
        String token = registerAndGetToken(uniqueEmail("crud"));

        long id = createTarea(token, "Comprar pan", "Ir a la panaderia");

        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].title").value("Comprar pan"))
                .andExpect(jsonPath("$.data[0].description").value("Ir a la panaderia"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.limit").value(10))
                .andExpect(jsonPath("$.total").value(1));

        // PUT con el token SIN el prefijo "Bearer": el filtro acepta ambos formatos
        mockMvc.perform(put("/tareas/" + id)
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(JSON)
                        .content("""
                                {"title":"Comprar pan integral","description":"Actualizada"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Comprar pan integral"))
                .andExpect(jsonPath("$.description").value("Actualizada"));

        mockMvc.perform(delete("/tareas/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void laTareaNoSePuedeModificarNiBorrarDesdeOtroUsuario() throws Exception {
        String tokenAna = registerAndGetToken(uniqueEmail("ana"));
        String tokenBeto = registerAndGetToken(uniqueEmail("beto"));
        long idDeAna = createTarea(tokenAna, "Solo de Ana", null);

        // La tarea existe pero es de Ana: primero 403 Forbidden
        mockMvc.perform(put("/tareas/" + idDeAna)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeto)
                        .contentType(JSON)
                        .content("{\"title\":\"Hackeada\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"));

        mockMvc.perform(delete("/tareas/" + idDeAna)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeto))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"));

        // Id inexistente: 404 antes que cualquier comprobación de propiedad
        mockMvc.perform(put("/tareas/99999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeto)
                        .contentType(JSON)
                        .content("{\"title\":\"X\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Not found"));

        mockMvc.perform(delete("/tareas/99999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeto))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Not found"));

        // Cada usuario solo ve lo suyo
        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenBeto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/tareas").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void paginacionSearchYOrdenamiento() throws Exception {
        String token = registerAndGetToken(uniqueEmail("page"));
        createTarea(token, "Comprar pan", "Ir a la panaderia");
        createTarea(token, "Estudiar Java", "Repasar JWT");
        createTarea(token, "Lavar ropa", null);

        // page=1 es la primera página; limit=2 devuelve 2 de las 3 tareas
        mockMvc.perform(get("/tareas")
                        .param("page", "1")
                        .param("limit", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.limit").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.data", hasSize(2)));

        // Segunda página: queda 1 elemento
        mockMvc.perform(get("/tareas")
                        .param("page", "2")
                        .param("limit", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].title").value("Lavar ropa"));

        // search por título (sin distinguir mayúsculas)
        mockMvc.perform(get("/tareas")
                        .param("search", "java")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Estudiar Java"));

        // search por descripción
        mockMvc.perform(get("/tareas")
                        .param("search", "panaderia")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Comprar pan"));

        // Orden descendente por título
        mockMvc.perform(get("/tareas")
                        .param("sortBy", "title")
                        .param("order", "desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Lavar ropa"))
                .andExpect(jsonPath("$.data[1].title").value("Estudiar Java"))
                .andExpect(jsonPath("$.data[2].title").value("Comprar pan"));

        // Validaciones de paginación y orden
        mockMvc.perform(get("/tareas").param("sortBy", "password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/tareas").param("page", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/tareas").param("limit", "101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/tareas").param("order", "xyz")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
