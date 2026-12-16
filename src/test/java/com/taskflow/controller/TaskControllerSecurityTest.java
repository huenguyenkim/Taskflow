package com.taskflow.controller;

import com.taskflow.dto.response.TaskResponse;
import com.taskflow.entity.Role;
import com.taskflow.entity.Task;
import com.taskflow.entity.TaskStatus;
import com.taskflow.entity.User;
import com.taskflow.exception.ForbiddenException;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.TaskService;
import com.taskflow.service.impl.TaskServiceImpl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TaskController.class)
class TaskControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TaskService taskService;

    @Test
    @WithMockUser(username = "a@test.com", roles = {"USER"})
    void getTask_whenServiceThrowsForbidden_shouldReturn403() throws Exception {

        when(taskService.getTaskById(100L))
                .thenThrow(new ForbiddenException("Bạn không có quyền truy cập task này"));

        mockMvc.perform(get("/api/tasks/100"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "a@test.com", roles = {"USER"})
    void createTask_whenBlankTitle_shouldReturn400() throws Exception {

        String json = "{\"title\": \"\", \"description\": \"desc\"}";

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "a@test.com", roles = {"USER"})
    void createTask_whenValid_shouldReturn201() throws Exception {

        TaskResponse response = new TaskResponse();
        response.setId(1L);
        response.setTitle("Learn Java");

        when(taskService.createTask(any(com.taskflow.dto.request.TaskRequest.class)))
                .thenReturn(response);

        String json = "{\"title\": \"Learn Java\", \"description\": \"Study Spring Boot\", \"status\": \"TODO\"}";

        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = "admin@test.com", roles = {"ADMIN"})
    void getTasks_asAdmin_shouldReturn200() throws Exception {

        when(taskService.getTasks(anyInt(), anyInt(), anyString(), anyString(),
                anyString(), anyString()))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isOk());
    }
}