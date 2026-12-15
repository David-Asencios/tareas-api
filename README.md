# Tareas API

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white)
![JWT](https://img.shields.io/badge/JWT-HS256-black)
![Tests](https://img.shields.io/badge/tests-6%20passing-brightgreen)
[![CI](https://github.com/David-Asencios/tareas-api/actions/workflows/ci.yml/badge.svg)](https://github.com/David-Asencios/tareas-api/actions/workflows/ci.yml)

API RESTful para gestión de tareas personales con autenticación **JWT**. Cada usuario
se registra, inicia sesión y administra únicamente sus propias tareas.

El proyecto está pensado como pieza de portafolio: arquitectura por capas clara, sin
sobreingeniería, con pruebas de integración que cubren el flujo completo y decisiones
de diseño fáciles de explicar en una entrevista técnica.

---

## Stack

| Tecnología | Uso |
|---|---|
| Java 21 | Lenguaje |
| Spring Boot 4.1.2 | Framework base (Spring Framework 7, Jackson 3) |
| Spring Security 7.1 | Autenticación stateless con JWT |
| Spring Data JPA / Hibernate 7 | Persistencia |
| MySQL 8 | Base de datos |
| jjwt 0.12.6 | Generación y validación de JWT (HS256) |
| BCrypt | Hash de contraseñas |
| JUnit 5 + MockMvc + H2 | Pruebas de integración |
| Maven Wrapper | Build reproducible sin instalar Maven |

---

## Arquitectura

Flujo único de dependencias: **controller → service → repository**. El controller nunca
accede a la base de datos directamente.

```
Cliente HTTP
    │  Authorization: Bearer <jwt>
    ▼
JwtAuthFilter ──► SecurityContext ──► TareaController ──► TareaService ──► TareaRepository ──► MySQL
```

```
src/main/java/com/example/tareas/
├── controller/      AuthController, TareaController
├── service/         AuthService, TareaService  (reglas de negocio y ownership)
├── repository/      UserRepository, TareaRepository
├── entity/          User, Tarea
├── dto/             Records de entrada/salida (TareaRequest, PageResponse, ...)
├── security/        JwtService, JwtAuthFilter, SecurityConfig
└── exception/       ApiException, GlobalExceptionHandler
```

### Decisiones de diseño

- **Sin sobreingeniería:** DTOs con `record`, mapeo explícito en el servicio, sin Lombok ni MapStruct.
- **Propiedad de la tarea:** el usuario se obtiene del JWT, nunca del body ni de la URL.
  Si la tarea no existe se responde `404`; si existe pero es de otro usuario, `403`.
- **JWT stateless:** token firmado con HS256, `sub` = email, expiración configurable.
  Se acepta tanto `Authorization: Bearer <token>` como `Authorization: <token>`.
- **Paginación con índice 1:** `page=1` es la primera página; internamente se usa `PageRequest.of(page - 1, limit)`.
- **Ordenamiento seguro:** `sortBy` limitado a una whitelist (`id`, `title`, `createdAt`).
- **Errores uniformes:** todas las respuestas de error usan `{"message": "..."}`.

---

## Requisitos previos

- **Java 21** (`java -version`)
- **MySQL 8** en ejecución (local o remoto)
- No hace falta instalar Maven: el proyecto incluye el wrapper (`mvnw` / `mvnw.cmd`)

---

## Configuración

La aplicación lee estas variables de entorno (con valores por defecto para desarrollo):

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/tareas_api?...` | URL JDBC. `createDatabaseIfNotExist=true` crea la BD en el primer arranque |
| `DB_USERNAME` | `root` | Usuario de MySQL |
| `DB_PASSWORD` | `root` | Contraseña de MySQL |
| `JWT_SECRET` | secreto de desarrollo | Clave de firma. **Mínimo 32 caracteres** |
| `JWT_EXPIRATION_MS` | `86400000` | Vigencia del token (24 h) |
| `SERVER_PORT` | `8080` | Puerto HTTP |

**PowerShell**

```powershell
$env:DB_USERNAME="root"
$env:DB_PASSWORD="tu_password"
$env:JWT_SECRET="cambia-esta-clave-por-una-larga-y-segura-123456"
```

**Bash**

```bash
export DB_USERNAME=root
export DB_PASSWORD=tu_password
export JWT_SECRET=cambia-esta-clave-por-una-larga-y-segura-123456
```

> No subas secretos al repositorio. `.env`, `application-local.yml` y `target/` están en `.gitignore`.

---

## Ejecución

```powershell
# Desarrollo (crea/actualiza las tablas con ddl-auto=update)
.\mvnw.cmd spring-boot:run
```

```bash
./mvnw spring-boot:run
```

```powershell
# Build + tests + jar ejecutable
.\mvnw.cmd clean package

# Ejecutar el jar
java -jar target/tareas-api-0.0.1-SNAPSHOT.jar
```

Los tests usan **H2 en memoria** (perfil `test`), por lo que no necesitan MySQL:

```powershell
.\mvnw.cmd test
```

La API queda disponible en `http://localhost:8080`.

---

## Contrato de la API

| Método | Ruta | Auth | Body | Éxito |
|---|---|---|---|---|
| `POST` | `/register` | No | `{name, email, password}` | `201 {"token"}` |
| `POST` | `/login` | No | `{email, password}` | `200 {"token"}` |
| `POST` | `/tareas` | JWT | `{title, description}` | `201 {id, title, description}` |
| `PUT` | `/tareas/{id}` | JWT | `{title, description}` | `200 {id, title, description}` |
| `DELETE` | `/tareas/{id}` | JWT | — | `204` sin body |
| `GET` | `/tareas` | JWT | — | `200 {data, page, limit, total}` |

### Parámetros de `GET /tareas`

| Parámetro | Default | Reglas |
|---|---|---|
| `page` | `1` | Entero ≥ 1 (1 = primera página) |
| `limit` | `10` | Entero entre 1 y 100 |
| `search` | — | Filtro opcional por título o descripción (sin distinguir mayúsculas) |
| `sortBy` | `id` | `id`, `title` o `createdAt` |
| `order` | `asc` | `asc` o `desc` |

### Errores

Todos los errores comparten el formato `{"message": "..."}`:

| Código | Cuándo |
|---|---|
| `400` | Datos inválidos, paginación fuera de rango u orden no permitido |
| `401` | Token ausente, inválido o expirado · credenciales incorrectas |
| `403` | La tarea existe pero pertenece a otro usuario |
| `404` | La tarea no existe |
| `409` | El email ya está registrado |

---

## Ejemplos con `curl`

Los ejemplos usan `jq` para extraer el token (opcional; también puedes copiarlo a mano).

```bash
BASE_URL="http://localhost:8080"

# 1) Registro -> 201 {"token":"..."}
curl -i -X POST "$BASE_URL/register" \
  -H "Content-Type: application/json" \
  -d '{"name":"David","email":"david@example.com","password":"secreto123"}'

TOKEN=$(curl -s -X POST "$BASE_URL/register" \
  -H "Content-Type: application/json" \
  -d '{"name":"David","email":"david@example.com","password":"secreto123"}' | jq -r .token)

# 2) Login -> 200 {"token":"..."}
curl -i -X POST "$BASE_URL/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"david@example.com","password":"secreto123"}'

# 3) Crear tarea -> 201 {"id":1,"title":"Comprar pan","description":"Ir a la panaderia"}
curl -i -X POST "$BASE_URL/tareas" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Comprar pan","description":"Ir a la panaderia"}'

# 4) Actualizar tarea -> 200
curl -i -X PUT "$BASE_URL/tareas/1" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Comprar pan integral","description":"Actualizada"}'

# 5) Listar con paginación, búsqueda y orden -> 200
curl -i "$BASE_URL/tareas?page=1&limit=10&search=pan&sortBy=title&order=asc" \
  -H "Authorization: Bearer $TOKEN"

# 6) Eliminar tarea -> 204 sin body
curl -i -X DELETE "$BASE_URL/tareas/1" \
  -H "Authorization: Bearer $TOKEN"
```

Respuesta de `GET /tareas`:

```json
{
  "data": [
    { "id": 1, "title": "Comprar pan", "description": "Ir a la panaderia" }
  ],
  "page": 1,
  "limit": 10,
  "total": 1
}
```

> El header también se acepta sin el prefijo: `Authorization: <token>`.
>
> En **PowerShell 5.1** evita `curl.exe -d '{"a":"b"}'`: el shell elimina las comillas
> internas del JSON. Usa `Invoke-RestMethod`:
>
> ```powershell
> $registro = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/register" `
>   -ContentType "application/json" `
>   -Body '{"name":"David","email":"david@example.com","password":"secreto123"}'
> $token = $registro.token
> ```

---

## Base de datos

Con `ddl-auto=update`, Hibernate crea el esquema `tareas_api` y las tablas:

- **`users`**: `id`, `name`, `email` (único), `password` (hash BCrypt), `created_at`
- **`tareas`**: `id`, `user_id` (FK → `users`, `ON DELETE CASCADE`), `title`, `description`, `created_at`

Todas las consultas de `tareas` filtran por `user_id`, y existe un índice sobre esa columna.

---

## Pruebas

`TareasApiIntegrationTest` cubre:

- Registro, login, email duplicado y credenciales incorrectas
- `401` sin token, con token basura y con token manipulado
- CRUD completo (incluye aceptar el token con y sin `Bearer`)
- Regla `403` entre dos usuarios y `404` antes que `403`
- Paginación, `search` por título/descripción y `sortBy`/`order` (más casos inválidos)

---

## Autor

**David Asencios** — proyecto de portafolio backend.
