package com.example.tareas.service;

import com.example.tareas.dto.PageResponse;
import com.example.tareas.dto.TareaRequest;
import com.example.tareas.dto.TareaResponse;
import com.example.tareas.entity.Tarea;
import com.example.tareas.entity.User;
import com.example.tareas.exception.ApiException;
import com.example.tareas.repository.TareaRepository;
import com.example.tareas.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class TareaService {

    // Whitelist: el cliente solo puede ordenar por propiedades reales de la entidad.
    // Ordenar por un string arbitrario permitiría errores 500 o consultas inesperadas.
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "title", "createdAt");

    private final TareaRepository tareaRepository;
    private final UserRepository userRepository;

    public TareaService(TareaRepository tareaRepository, UserRepository userRepository) {
        this.tareaRepository = tareaRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TareaResponse create(TareaRequest request, String email) {
        User user = currentUser(email);

        Tarea tarea = new Tarea();
        tarea.setTitle(request.title().trim());
        tarea.setDescription(request.description());
        tarea.setUser(user);
        tareaRepository.save(tarea);

        return toResponse(tarea);
    }

    @Transactional
    public TareaResponse update(Long id, TareaRequest request, String email) {
        User user = currentUser(email);
        Tarea tarea = loadOwnedTarea(id, user);

        tarea.setTitle(request.title().trim());
        tarea.setDescription(request.description());

        return toResponse(tarea);
    }

    @Transactional
    public void delete(Long id, String email) {
        User user = currentUser(email);
        tareaRepository.delete(loadOwnedTarea(id, user));
    }

    @Transactional(readOnly = true)
    public PageResponse list(int page, int limit, String search, String sortBy, String order, String email) {
        validatePagination(page, limit);
        User user = currentUser(email);

        // page viene con índice 1 (primera página = 1) y Spring usa índice 0.
        // Por eso restamos 1: page=1 -> PageRequest.of(0, limit).
        Pageable pageable = PageRequest.of(page - 1, limit, resolveSort(sortBy, order));

        Page<Tarea> result = (search == null || search.isBlank())
                ? tareaRepository.findByUserId(user.getId(), pageable)
                : tareaRepository.searchByUserId(user.getId(), search.trim(), pageable);

        List<TareaResponse> data = result.getContent().stream()
                .map(this::toResponse)
                .toList();

        // Devolvemos el page/limit pedidos (base 1) y el total de elementos del usuario
        return new PageResponse(data, page, limit, result.getTotalElements());
    }

    /**
     * Busca al usuario autenticado a partir del email que puso el filtro JWT en el token.
     * Si el usuario ya no existe, el token deja de ser válido: 401.
     */
    private User currentUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unauthorized"));
    }

    /**
     * Regla de propiedad: primero 404 si la tarea no existe y, solo después,
     * 403 si existe pero pertenece a otro usuario.
     * En ese orden el cliente distingue "no existe" de "no es tuya" (contrato de la API).
     */
    private Tarea loadOwnedTarea(Long id, User user) {
        Tarea tarea = tareaRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));

        if (!tarea.getUser().getId().equals(user.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden");
        }
        return tarea;
    }

    private Sort resolveSort(String sortBy, String order) {
        if (sortBy == null || !ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "sortBy must be one of: id, title, createdAt");
        }

        Sort.Direction direction;
        if ("asc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "order must be asc or desc");
        }

        return Sort.by(direction, sortBy);
    }

    private void validatePagination(int page, int limit) {
        if (page < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be greater than or equal to 1");
        }
        if (limit < 1 || limit > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "limit must be between 1 and 100");
        }
    }

    private TareaResponse toResponse(Tarea tarea) {
        return new TareaResponse(tarea.getId(), tarea.getTitle(), tarea.getDescription());
    }
}
