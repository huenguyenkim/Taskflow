package com.taskflow.security;

import com.taskflow.controller.TaskController;
import com.taskflow.service.TaskService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.SignatureException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TaskController.class)
class JwtAuthenticationFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    @MockBean
    private TaskService taskService;

    @Test
    void malformedJwt_shouldReturn401() throws Exception {
        when(jwtService.extractUsername("not.a.jwt"))
                .thenThrow(new MalformedJwtException("Malformed token"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredJwt_shouldReturn401() throws Exception {
        when(jwtService.extractUsername("expired.token.value"))
                .thenThrow(new ExpiredJwtException(null, null, "Token expired"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer expired.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongSignatureJwt_shouldReturn401() throws Exception {
        when(jwtService.extractUsername("bad.signature.token"))
                .thenThrow(new SignatureException("Invalid signature"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer bad.signature.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void genericJwtException_shouldReturn401() throws Exception {
        when(jwtService.extractUsername("any.invalid.token"))
                .thenThrow(new JwtException("Invalid token"));

        mockMvc.perform(get("/api/tasks")
                        .header("Authorization", "Bearer any.invalid.token"))
                .andExpect(status().isUnauthorized());
    }
}