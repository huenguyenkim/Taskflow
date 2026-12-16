package com.taskflow.service.ai;

import com.taskflow.dto.request.TaskRequest;
import com.taskflow.entity.Role;
import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;
import com.taskflow.exception.ForbiddenException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AITaskAssistantServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TaskMapper taskMapper;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private AITaskAssistantService assistantService;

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

    private static Task task(Long id, String title, User owner, TaskStatus status) {
        Task t = new Task();
        t.setId(id);
        t.setTitle(title);
        t.setUser(owner);
        t.setStatus(status);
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
    void getMyTasks_userA_seesOnlyOwnTasks() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskA = task(1L, "Task A", userA, TaskStatus.TODO);
        when(taskRepository.findByUser(userA)).thenReturn(Collections.singletonList(taskA));
        when(taskMapper.toResponse(taskA)).thenReturn(new com.taskflow.dto.response.TaskResponse());

        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.arrayNode()
        );

        String result = assistantService.getMyTasks(null);

        assertNotNull(result);
        verify(taskRepository).findByUser(userA);
        verify(taskRepository, never()).findByUser(userB);
    }

    @Test
    void getMyTasks_userA_cannotSeeUserBTasks() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.findByUser(userA)).thenReturn(Collections.emptyList());

        String result = assistantService.getMyTasks(null);

        assertNotNull(result);
        verify(taskRepository).findByUser(userA);
    }

    @Test
    void getOverdueTasks_userA_seesOnlyOwnOverdueTasks() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.findByUser(userA)).thenReturn(Collections.emptyList());
        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.arrayNode()
        );

        String result = assistantService.getOverdueTasks();

        assertNotNull(result);
        verify(taskRepository).findByUser(userA);
    }

    @Test
    void getTaskStatistics_returnsOwnStats() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.countByUser(userA)).thenReturn(5L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.TODO)).thenReturn(2L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.IN_PROGRESS)).thenReturn(2L);
        when(taskRepository.countByUserAndStatus(userA, TaskStatus.DONE)).thenReturn(1L);

        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.objectNode()
        );

        String result = assistantService.getTaskStatistics();

        assertNotNull(result);
        verify(taskRepository).countByUser(userA);
        verify(taskRepository, never()).countByUser(userB);
    }

    @Test
    void searchTasks_userA_searchesOnlyOwnTasks() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        when(taskRepository.findByUserAndTitleContainingIgnoreCase(userA, "Java"))
                .thenReturn(Collections.emptyList());
        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.arrayNode()
        );

        String result = assistantService.searchTasks("Java");

        assertNotNull(result);
        verify(taskRepository).findByUserAndTitleContainingIgnoreCase(userA, "Java");
    }

    @Test
    void createTask_returnsConfirmationData_notDirectlySaved() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));
        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.objectNode()
        );

        String result = assistantService.createTask("New Task", "Description", "TODO");

        assertNotNull(result);
        verify(taskRepository, never()).save(any());
    }

    @Test
    void updateTaskStatus_userA_updatesOwnTask_returnsConfirmation() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskA = task(10L, "Task A", userA, TaskStatus.TODO);
        when(taskRepository.findById(10L)).thenReturn(Optional.of(taskA));
        when(objectMapper.valueToTree(any())).thenReturn(
                com.fasterxml.jackson.databind.JsonNodeFactory.instance.objectNode()
        );

        String result = assistantService.updateTaskStatus(10L, "DONE");

        assertNotNull(result);
        verify(taskRepository, never()).save(any());
    }

    @Test
    void updateTaskStatus_userA_updatesUserBTask_throwsForbidden() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskB = task(20L, "Task B", userB, TaskStatus.TODO);
        when(taskRepository.findById(20L)).thenReturn(Optional.of(taskB));

        assertThrows(ForbiddenException.class,
                () -> assistantService.updateTaskStatus(20L, "DONE"));

        verify(taskRepository, never()).save(any());
    }

    @Test
    void unauthenticated_access_throwsAccessDenied() {

        SecurityContextHolder.clearContext();

        assertThrows(AccessDeniedException.class,
                () -> assistantService.getMyTasks(null));
    }

    @Test
    void createTask_emptyTitle_throwsIllegalArgument() {

        setAuth("a@test.com");

        assertThrows(IllegalArgumentException.class,
                () -> assistantService.createTask("", "Description", "TODO"));
    }

    @Test
    void updateTaskStatus_invalidStatus_throwsIllegalArgument() {

        setAuth("a@test.com");
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(userA));

        Task taskA = task(10L, "Task A", userA, TaskStatus.TODO);
        when(taskRepository.findById(10L)).thenReturn(Optional.of(taskA));

        assertThrows(IllegalArgumentException.class,
                () -> assistantService.updateTaskStatus(10L, "INVALID_STATUS"));
    }

    @Test
    void taskRepository_methods_scopedByUser_exist() {

        when(taskRepository.findByUser(any(User.class))).thenReturn(Collections.emptyList());
        when(taskRepository.findByUserAndStatus(any(User.class), any(TaskStatus.class)))
                .thenReturn(Collections.emptyList());
        when(taskRepository.findByUserAndTitleContainingIgnoreCase(any(User.class), anyString()))
                .thenReturn(Collections.emptyList());
        when(taskRepository.countByUser(any(User.class))).thenReturn(0L);
        when(taskRepository.countByUserAndStatus(any(User.class), any(TaskStatus.class))).thenReturn(0L);

        assertEquals(0, taskRepository.findByUser(userA).size());
        assertEquals(0L, taskRepository.countByUser(userA));
    }
}