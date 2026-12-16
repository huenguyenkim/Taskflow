package com.taskflow.service;

import com.taskflow.dto.request.TaskRequest;
import com.taskflow.dto.response.TaskResponse;
import com.taskflow.entity.Role;
import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;
import com.taskflow.exception.ForbiddenException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.impl.TaskServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskServiceOwnershipTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TaskMapper taskMapper;

    @InjectMocks
    private TaskServiceImpl taskService;

    private final User userA = user(1L, "a@test.com", Role.USER);
    private final User userB = user(2L, "b@test.com", Role.USER);
    private final User admin = user(3L, "admin@test.com", Role.ADMIN);

    private static User user(Long id, String email, Role role) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setRole(role);
        return u;
    }

    private static Task task(Long id, String title, User owner) {
        Task t = new Task();
        t.setId(id);
        t.setTitle(title);
        t.setUser(owner);
        return t;
    }

    private void setAuth(String email) {
        Authentication auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getName()).thenReturn(email);
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
    }

    @Test
    void getTaskById_userA_accessesOwnTask_shouldSucceed() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task ownTask = task(10L, "Task of A", userA);
        when(taskRepository.findByIdAndUser(10L, userA)).thenReturn(Optional.of(ownTask));
        when(taskMapper.toResponse(ownTask)).thenReturn(new TaskResponse());

        TaskResponse result = taskService.getTaskById(10L);

        assertNotNull(result);
        verify(taskRepository).findByIdAndUser(10L, userA);
    }

    @Test
    void getTaskById_userA_accessesUserBTask_shouldThrowNotFound() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.findByIdAndUser(20L, userA)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.getTaskById(20L)
        );

        assertTrue(ex.getMessage().contains("20L"));
        verify(taskRepository).findByIdAndUser(20L, userA);
    }

    @Test
    void getTaskById_admin_accessesUserBTask_shouldSucceed() {

        setAuth("admin@test.com");
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(admin));

        Task taskOfB = task(20L, "Task of B", userB);
        when(taskRepository.findById(20L)).thenReturn(Optional.of(taskOfB));
        when(taskMapper.toResponse(taskOfB)).thenReturn(new TaskResponse());

        TaskResponse result = taskService.getTaskById(20L);

        assertNotNull(result);
        verify(taskRepository).findById(20L);
    }

    @Test
    void updateTask_userA_updatesUserBTask_shouldThrowNotFound() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskOfB = task(30L, "Task of B", userB);
        when(taskRepository.findByIdAndUser(30L, userA)).thenReturn(Optional.empty());

        TaskRequest request = new TaskRequest();
        request.setTitle("New title");

        assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.updateTask(30L, request)
        );

        verify(taskRepository, never()).save(any());
    }

    @Test
    void deleteTask_userA_deletesUserBTask_shouldThrowNotFound() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.findByIdAndUser(40L, userA)).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> taskService.deleteTask(40L)
        );

        verify(taskRepository, never()).delete(any());
    }

    @Test
    void getTasks_userA_scopesToOwnTasksOnly() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskA = task(1L, "Task A", userA);
        Page<Task> page = new PageImpl<>(List.of(taskA), PageRequest.of(0, 10), 1);
        when(taskRepository.findByUser(
                eq(userA),
                any(org.springframework.data.domain.Pageable.class)
        )).thenReturn(page);

        Page<TaskResponse> result = taskService.getTasks(0, 10, "createdAt", "desc", null, null);

        assertEquals(1, result.getTotalElements());
        verify(taskRepository).findByUser(eq(userA), any());
    }

    @Test
    void getDashboard_userA_countsOwnTasksOnly() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.countByUser(userA)).thenReturn(5L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.TODO)).thenReturn(2L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.IN_PROGRESS)).thenReturn(2L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.DONE)).thenReturn(1L);

        var dashboard = taskService.getDashboard();

        assertEquals(5, dashboard.totalTasks());
        assertEquals(2, dashboard.todoTasks());
        assertEquals(2, dashboard.inProgressTasks());
        assertEquals(1, dashboard.doneTasks());

        verify(taskRepository, never()).count();
    }
}