package com.taskflow.service;

import com.taskflow.dto.request.ai.AiTaskGenerationRequest;
import com.taskflow.dto.response.ai.AiTaskGenerationResponse;

public interface TaskGenerationService {

    /**
     * Sinh các gợi ý task từ mô tả tự nhiên bằng Spring AI.
     * Không tự động lưu task vào database.
     *
     * @param request yêu cầu sinh task (description, technology, deadline)
     * @param email   email user hiện tại (lấy từ SecurityContext, KHÔNG tin tưởng LLM)
     * @return danh sách task gợi ý
     */
    AiTaskGenerationResponse generateTasks(
            AiTaskGenerationRequest request,
            String email
    );
}