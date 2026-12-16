package com.taskflow.repository;

import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TaskRepository
        extends JpaRepository<Task, Long> {

    Page<Task> findByTitleContainingIgnoreCase(
            String keyword,
            Pageable pageable
    );

    Page<Task> findByStatus(
            TaskStatus status,
            Pageable pageable
    );

    Page<Task> findByTitleContainingIgnoreCaseAndStatus(
            String keyword,
            TaskStatus status,
            Pageable pageable
    );

    long countByStatus(
            TaskStatus status
    );

    // --- Scope theo user (bảo mật dữ liệu chéo user) ---

    Page<Task> findByUser(
            User user,
            Pageable pageable
    );

    Page<Task> findByUserAndTitleContainingIgnoreCase(
            User user,
            String keyword,
            Pageable pageable
    );

    Page<Task> findByUserAndStatus(
            User user,
            TaskStatus status,
            Pageable pageable
    );

    Page<Task> findByUserAndTitleContainingIgnoreCaseAndStatus(
            User user,
            String keyword,
            TaskStatus status,
            Pageable pageable
    );

    long countByUser(
            User user
    );

    long countByUserAndStatus(
            User user,
            TaskStatus status
    );

    Optional<Task> findByIdAndUser(
            Long id,
            User user
    );

    boolean existsByIdAndUser(
            Long id,
            User user
    );
}