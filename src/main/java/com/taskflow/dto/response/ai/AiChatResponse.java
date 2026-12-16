package com.taskflow.dto.response.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiChatResponse {

    private String response;
    private LocalDateTime timestamp;
    private List<ToolCallResult> toolCalls;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolCallResult {
        private String toolName;
        private String result;
        private Boolean requiresConfirmation;
    }
}