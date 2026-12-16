package com.taskflow.controller.ai;

import com.taskflow.dto.request.ai.AiChatRequest;
import com.taskflow.dto.response.ai.AiChatResponse;
import com.taskflow.service.ai.AITaskAssistantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@Slf4j
public class AiAssistantController {

    private final ChatClient chatClient;
    private final AITaskAssistantService taskAssistantService;

    /**
     * Chat với AI Task Assistant.
     * Hỗ trợ tool calling: getMyTasks, getOverdueTasks, getTaskStatistics,
     * searchTasks, createTask, updateTaskStatus.
     *
     * Endpoint: POST /api/ai/chat
     * Security: Chỉ user đã authenticate. Email lấy từ SecurityContext.
     */
    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(
            @Valid @RequestBody AiChatRequest request
    ) {

        // Lấy email từ SecurityContext (trusted server-side context)
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        String userMessage = request.getMessage();

        try {
            // Gọi Spring AI ChatClient với tools đã đăng ký
            String aiResponse = chatClient.prompt()
                    .user(userMessage)
                    .call()
                    .content();

            AiChatResponse response = new AiChatResponse();
            response.setResponse(aiResponse);
            response.setTimestamp(LocalDateTime.now());
            response.getToolCalls().add(
                    new AiChatResponse.ToolCallResult(
                            "chat",
                            aiResponse,
                            false
                    )
            );

            log.info("AI chat completed for userEmail={}", email);

            return ResponseEntity.ok(response);

        } catch (Exception ex) {
            log.error("AI chat error for userEmail={}", email, ex);

            AiChatResponse errorResponse = new AiChatResponse();
            errorResponse.setResponse("Xin lỗi, có lỗi xảy ra khi xử lý yêu cầu của bạn: " + ex.getMessage());
            errorResponse.setTimestamp(LocalDateTime.now());

            return ResponseEntity.ok(errorResponse);
        }
    }
}