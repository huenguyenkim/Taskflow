package com.taskflow.service.impl;

import com.taskflow.dto.request.ai.AiTaskGenerationRequest;
import com.taskflow.dto.response.ai.AiTaskGenerationResponse;
import com.taskflow.dto.response.ai.AiTaskSuggestion;
import com.taskflow.entity.User;
import com.taskflow.exception.AiServiceException;
import com.taskflow.exception.BadRequestException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.TaskGenerationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.options.ChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskGenerationServiceImpl implements TaskGenerationService {

    private final ChatClient chatClient;

    private final ObjectMapper objectMapper;

    private final UserRepository userRepository;

    // --- Request limit per user per hour (in-memory, no Redis justified yet) ---
    @Value("${ai.request.limit-per-user-per-hour:10}")
    private int requestLimitPerUserPerHour;

    private static final class UserRequestCount {
        final AtomicInteger count = new AtomicInteger(0);
        Instant windowStart = Instant.now();
    }

    private final Map<Long, UserRequestCount> userRequestCounts = new ConcurrentHashMap<>();

    // --- Prompt template (system instruction for structured output) ---
    private static final String SYSTEM_PROMPT =
            """
            You are a professional project planning assistant.
            Generate structured task suggestions from the user's project description.
            Return ONLY a valid JSON object with a single field "tasks" which is an array of task objects.
            Each task object must have exactly these fields:
            - "title": string (task title, max 255 chars)
            - "priority": string (one of: HIGH, MEDIUM, LOW)
            - "estimatedHours": positive integer (estimated hours to complete)
            
            Rules:
            - Break down the project into 3-8 actionable tasks.
            - Priorities must be HIGH, MEDIUM, or LOW only.
            - Estimated hours must be a positive integer (1-200).
            - Do NOT include any markdown code fences, explanations, or extra text outside the JSON.
            - Do NOT include any task that has already been completed.
            - Output must be valid JSON that can be parsed by Jackson.
            """;

    @Override
    public AiTaskGenerationResponse generateTasks(
            AiTaskGenerationRequest request,
            String email
    ) {

        // 1. Tra cứu user từ email (trusted từ SecurityContext, không từ LLM)
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        Long userId = user.getId();

        // 2. Rate limit check (theo userId)
        checkRateLimit(userId);

        try {
            // 3. Build user prompt with context
            String userPrompt = buildUserPrompt(request);

            // 4. Call Spring AI ChatClient
            String rawResponse = chatClient.prompt()
                    .messages(
                            new SystemMessage(SYSTEM_PROMPT),
                            new UserMessage(userPrompt)
                    )
                    .options(ChatOptions.builder()
                            .build())
                    .call()
                    .content();

            // 5. Convert raw AI response to structured DTO
            AiTaskGenerationResponse response = parseAiResponse(rawResponse);

            // 6. Validate response
            if (response == null || response.getTasks() == null || response.getTasks().isEmpty()) {
                throw new AiServiceException("AI returned empty task list");
            }

            // 7. Monitor token usage (log only, never expose API key)
            log.info("AI task generation completed for userId={}: {} tasks suggested",
                    userId, response.getTasks().size());

            return response;

        } catch (org.springframework.ai.chat.client.exceptions.AiClientException ex) {
            // Provider failure / timeout / network error
            throw new AiServiceException("AI provider error: " + ex.getMessage(), ex);
        } catch (AiServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiServiceException("Unexpected AI error: " + ex.getMessage(), ex);
        } finally {
            // Increment request count after attempt (theo userId)
            incrementRequestCount(userId);
        }
    }

    /**
     * Parse raw AI response text into AiTaskGenerationResponse DTO.
     * Uses Jackson to deserialize JSON. Handles cases where AI wraps JSON in markdown.
     */
    private AiTaskGenerationResponse parseAiResponse(String rawResponse) {

        if (rawResponse == null || rawResponse.isBlank()) {
            throw new AiServiceException("AI returned empty response");
        }

        String json = rawResponse.trim();

        // Strip markdown code fences if AI wrapped the JSON
        if (json.startsWith("```")) {
            int firstNewline = json.indexOf('\n');
            int lastFence = json.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                json = json.substring(firstNewline + 1, lastFence).trim();
            }
        }

        try {
            return objectMapper.readValue(json, AiTaskGenerationResponse.class);
        } catch (Exception ex) {
            throw new AiServiceException(
                    "Failed to parse AI response into task list: " + ex.getMessage(),
                    ex
            );
        }
    }

    private String buildUserPrompt(AiTaskGenerationRequest request) {

        StringBuilder sb = new StringBuilder();
        sb.append("Project description: ").append(request.getDescription()).append("\n");

        if (request.getTechnology() != null && !request.getTechnology().isEmpty()) {
            sb.append("Technologies: ").append(String.join(", ", request.getTechnology())).append("\n");
        }

        if (request.getDeadline() != null) {
            sb.append("Deadline: ").append(request.getDeadline()).append("\n");
        }

        sb.append("\nReturn the JSON response now.");
        return sb.toString();
    }

    private void checkRateLimit(Long userId) {

        UserRequestCount count = userRequestCounts.computeIfAbsent(
                userId,
                k -> new UserRequestCount()
        );

        Instant now = Instant.now();

        // Reset window if 1 hour has passed
        if (count.windowStart.isBefore(now.minus(1, ChronoUnit.HOURS))) {
            count.windowStart = now;
            count.count.set(0);
        }

        if (count.count.get() >= requestLimitPerUserPerHour) {
            throw new BadRequestException(
                    "AI request limit exceeded. Maximum " + requestLimitPerUserPerHour +
                            " requests per user per hour. Please try again later."
            );
        }
    }

    private void incrementRequestCount(Long userId) {

        UserRequestCount count = userRequestCounts.get(userId);
        if (count != null) {
            count.count.incrementAndGet();
        }
    }
}