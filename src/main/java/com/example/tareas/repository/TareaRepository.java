package com.example.tareas.repository;

import com.example.tareas.entity.Tarea;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TareaRepository extends JpaRepository<Tarea, Long> {

    // Spring Data resuelve "UserId" como la propiedad user.id de la entidad Tarea
    Page<Tarea> findByUserId(Long userId, Pageable pageable);

    @Query("""
            select t from Tarea t
            where t.user.id = :userId
              and (lower(t.title) like lower(concat('%', :search, '%'))
                   or lower(t.description) like lower(concat('%', :search, '%')))
            """)
    Page<Tarea> searchByUserId(@Param("userId") Long userId,
                               @Param("search") String search,
                               Pageable pageable);
}
