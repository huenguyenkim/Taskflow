package com.taskflow.controller;

import com.taskflow.dto.request.TaskRequest;
import com.taskflow.dto.response.DashboardResponse;
import com.taskflow.dto.response.TaskResponse;
import com.taskflow.exception.BadRequestException;
import com.taskflow.service.TaskService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "title", "description", "status", "createdAt", "updatedAt");

    private static final Set<String> ALLOWED_DIRECTIONS =
            Set.of("asc", "desc");

    private final TaskService taskService;

    @GetMapping
    public ResponseEntity<Page<TaskResponse>> getTasks(

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size,

            @RequestParam(defaultValue = "createdAt")
            String sortBy,

            @RequestParam(defaultValue = "desc")
            String direction,

            @RequestParam(required = false)
            String status,

            @RequestParam(required = false)
            String keyword

    ) {

        if (page < 0) {
            throw new BadRequestException("Trang (page) không được âm");
        }

        if (size < 1) {
            throw new BadRequestException("Kích thước trang (size) phải lớn hơn 0");
        }

        if (size > MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "Kích thước trang (size) tối đa là " + MAX_PAGE_SIZE
            );
        }

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException(
                    "Trường sắp xếp không được phép: " + sortBy
            );
        }

        if (!ALLOWED_DIRECTIONS.contains(direction.toLowerCase())) {
            throw new BadRequestException(
                    "Hướng sắp xếp không hợp lệ: " + direction
            );
        }

        return ResponseEntity.ok(

                taskService.getTasks(
                        page,
                        size,
                        sortBy,
                        direction,
                        status,
                        keyword
                )
        );
    }

    // Dashboard Statistics

    @GetMapping("/stats")
    public ResponseEntity<DashboardResponse> getDashboard() {

        return ResponseEntity.ok(
                taskService.getDashboard()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<TaskResponse> getTaskById(
            @PathVariable Long id
    ) {

        return ResponseEntity.ok(
                taskService.getTaskById(id)
        );
    }

    @PostMapping
    public ResponseEntity<TaskResponse> createTask(
            @Valid @RequestBody TaskRequest request
    ) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(taskService.createTask(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TaskResponse> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody TaskRequest request
    ) {

        return ResponseEntity.ok(
                taskService.updateTask(
                        id,
                        request
                )
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(
            @PathVariable Long id
    ) {

        taskService.deleteTask(id);

        return ResponseEntity.noContent().build();
    }
}