package com.taskflow.controller;

import com.taskflow.dto.request.ai.AiTaskGenerationRequest;
import com.taskflow.dto.response.ai.AiTaskGenerationResponse;
import com.taskflow.service.TaskGenerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final TaskGenerationService taskGenerationService;

    /**
     * Sinh cac goi y task tu mo ta tu nhien bang AI.
     * Khong tu dong luu task vao database. User phai review va xac nhan truoc khi luu.
     *
     * Endpoint: POST /api/ai/generate-tasks
     * Security: Chi user da authenticate. Email lay tu SecurityContext (trusted),
     * KHONG tin tuong userId tu LLM hoac client.
     */
    @PostMapping("/generate-tasks")
    public ResponseEntity<AiTaskGenerationResponse> generateTasks(
            @Valid @RequestBody AiTaskGenerationRequest request
    ) {

        // Lay email tu SecurityContext (la username theo User.getUsername()).
        // Day la trusted server-side authentication context.
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        AiTaskGenerationResponse response =
                taskGenerationService.generateTasks(request, email);

        return ResponseEntity.ok(response);
    }
}
