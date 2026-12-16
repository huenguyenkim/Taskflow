package com.taskflow.service.impl;

import com.taskflow.dto.request.TaskRequest;
import com.taskflow.dto.response.DashboardResponse;
import com.taskflow.dto.response.TaskResponse;
import com.taskflow.entity.Role;
import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;
import com.taskflow.exception.BadRequestException;
import com.taskflow.exception.ForbiddenException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.TaskService;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "title", "description", "status", "createdAt", "updatedAt");

    private final TaskRepository taskRepository;

    private final UserRepository userRepository;

    private final TaskMapper taskMapper;

    /**
     * Lấy user hiện tại từ SecurityContext.
     * Email được lưu làm username (xem User.getUsername()).
     */
    private User getCurrentUser() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ForbiddenException("Chưa xác thực");
        }

        String email = authentication.getName();

        return userRepository.findByEmail(email)
                .orElseThrow(
                        () -> new ResourceNotFoundException("User", "email", email)
                );
    }

    private boolean isAdmin(User user) {
        return user != null && user.getRole().equals(Role.ADMIN);
    }

    @Override
    @Transactional
    public TaskResponse createTask(TaskRequest request) {

        User user = getCurrentUser();

        Task task = taskMapper.toEntity(request, user);

        Task savedTask = taskRepository.save(task);

        return taskMapper.toResponse(savedTask);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TaskResponse> getTasks(
            int page,
            int size,
            String sortBy,
            String direction,
            String status,
            String keyword
    ) {

        User currentUser = getCurrentUser();
        boolean admin = isAdmin(currentUser);

        Sort sort = buildSort(sortBy, direction);
        Pageable pageable = PageRequest.of(page, size, sort);

        TaskStatus taskStatus = parseStatus(status);

        Page<Task> tasks;

        if (admin) {
            // ADMIN xem tất cả task trong hệ thống
            if (keyword != null && !keyword.isBlank() && taskStatus != null) {
                tasks = taskRepository.findByTitleContainingIgnoreCaseAndStatus(
                        keyword, taskStatus, pageable
                );
            } else if (keyword != null && !keyword.isBlank()) {
                tasks = taskRepository.findByTitleContainingIgnoreCase(
                        keyword, pageable
                );
            } else if (taskStatus != null) {
                tasks = taskRepository.findByStatus(taskStatus, pageable);
            } else {
                tasks = taskRepository.findAll(pageable);
            }
        } else {
            // USER chỉ xem task của chính mình
            if (keyword != null && !keyword.isBlank() && taskStatus != null) {
                tasks = taskRepository.findByUserAndTitleContainingIgnoreCaseAndStatus(
                        currentUser, keyword, taskStatus, pageable
                );
            } else if (keyword != null && !keyword.isBlank()) {
                tasks = taskRepository.findByUserAndTitleContainingIgnoreCase(
                        currentUser, keyword, pageable
                );
            } else if (taskStatus != null) {
                tasks = taskRepository.findByUserAndStatus(
                        currentUser, taskStatus, pageable
                );
            } else {
                tasks = taskRepository.findByUser(currentUser, pageable);
            }
        }

        return tasks.map(taskMapper::toResponse);
    }

    private Sort buildSort(String sortBy, String direction) {

        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException(
                    "Trường sắp xếp không được phép: " + sortBy
            );
        }

        boolean desc = "desc".equalsIgnoreCase(direction);
        return desc ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
    }

    private TaskStatus parseStatus(String status) {

        if (status == null || status.isBlank()) {
            return null;
        }

        try {
            return TaskStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(
                    "Trạng thái task không hợp lệ: " + status
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TaskResponse getTaskById(Long id) {

        User currentUser = getCurrentUser();
        boolean admin = isAdmin(currentUser);

        Task task;
        if (admin) {
            task = taskRepository.findById(id)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
        } else {
            task = taskRepository.findByIdAndUser(id, currentUser)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
            verifyOwnership(task, currentUser);
        }

        return taskMapper.toResponse(task);
    }

    @Override
    @Transactional
    public TaskResponse updateTask(
            Long id,
            TaskRequest request
    ) {

        User currentUser = getCurrentUser();
        boolean admin = isAdmin(currentUser);

        Task task;
        if (admin) {
            task = taskRepository.findById(id)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
        } else {
            task = taskRepository.findByIdAndUser(id, currentUser)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
            verifyOwnership(task, currentUser);
        }

        taskMapper.updateEntity(task, request);

        Task updatedTask = taskRepository.save(task);

        return taskMapper.toResponse(updatedTask);
    }

    @Override
    @Transactional
    public void deleteTask(Long id) {

        User currentUser = getCurrentUser();
        boolean admin = isAdmin(currentUser);

        Task task;
        if (admin) {
            task = taskRepository.findById(id)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
        } else {
            task = taskRepository.findByIdAndUser(id, currentUser)
                    .orElseThrow(
                            () -> new ResourceNotFoundException(
                                    "Task not found with id: " + id
                            )
                    );
            verifyOwnership(task, currentUser);
        }

        taskRepository.delete(task);
    }

    /**
     * Kiểm tra user hiện tại là chủ sở hữu task.
     * Nếu không -> ném ForbiddenException (403).
     */
    private void verifyOwnership(Task task, User currentUser) {

        if (task.getUser() == null
                || !task.getUser().getId().equals(currentUser.getId())) {

            throw new ForbiddenException(
                    "Bạn không có quyền truy cập task này"
            );
        }
    }

    // Dashboard Statistics

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {

        User currentUser = getCurrentUser();
        boolean admin = isAdmin(currentUser);

        long totalTasks;
        long todoTasks;
        long inProgressTasks;
        long doneTasks;

        if (admin) {
            totalTasks = taskRepository.count();
            todoTasks = taskRepository.countByStatus(TaskStatus.TODO);
            inProgressTasks = taskRepository.countByStatus(TaskStatus.IN_PROGRESS);
            doneTasks = taskRepository.countByStatus(TaskStatus.DONE);
        } else {
            totalTasks = taskRepository.countByUser(currentUser);
            todoTasks = taskRepository.countByUserAndStatus(currentUser, TaskStatus.TODO);
            inProgressTasks = taskRepository.countByUserAndStatus(currentUser, TaskStatus.IN_PROGRESS);
            doneTasks = taskRepository.countByUserAndStatus(currentUser, TaskStatus.DONE);
        }

        return new DashboardResponse(
                totalTasks,
                todoTasks,
                inProgressTasks,
                doneTasks
        );
    }
}