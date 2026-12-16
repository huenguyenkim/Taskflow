package com.taskflow.controller.ai;

import com.taskflow.dto.request.ai.DocumentQueryRequest;
import com.taskflow.dto.response.ai.RagQueryResponse;
import com.taskflow.service.ai.RagQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/rag")
@RequiredArgsConstructor
public class RagController {

    private final RagQueryService ragQueryService;

    /**
     * Hỏi đáp về tài liệu của chính mình bằng AI (RAG).
     * - Embed câu hỏi
     - Tìm đoạn tương đồng (cosine similarity) từ vector store in-memory
     - Build context từ các đoạn đã chọn
     - LLM trả lời câu hỏi dựa trên ngữ cảnh + trích dẫn nguồn
     *
     * Endpoint: POST /api/ai/rag/query
     * Security: Chỉ user đã authenticate. Email lấy từ SecurityContext.
     */
    @PostMapping("/query")
    public ResponseEntity<RagQueryResponse> query(
            @Valid @RequestBody DocumentQueryRequest request
    ) {

        // Lấy email từ SecurityContext (trusted server-side context)
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        RagQueryResponse response = ragQueryService.queryDocuments(request, email);

        return ResponseEntity.ok(response);
    }
}