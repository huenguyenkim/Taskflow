package com.taskflow.controller.ai;

import com.taskflow.dto.request.ai.DocumentUploadRequest;
import com.taskflow.dto.response.ai.DocumentResponse;
import com.taskflow.service.ai.DocumentIngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ai/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentIngestionService ingestionService;

    /**
     * Upload tài liệu.
     * - Chunk văn bản
     - Generate embedding (Spring AI OpenAIEmbedding)
     - Lưu vào vector store in-memory (sẵn thay pgvector sau)
     - Trả về metadata tài liệu
     *
     * Endpoint: POST /api/ai/documents/upload
     * Security: Chỉ user đã authenticate. Email lấy từ SecurityContext.
     */
    @PostMapping("/upload")
    public ResponseEntity<DocumentResponse> uploadDocument(
            @Valid @RequestBody DocumentUploadRequest request
    ) {

        // Lấy email từ SecurityContext (trusted server-side context)
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        DocumentResponse document = ingestionService.uploadDocument(request, email);

        return ResponseEntity.status(HttpStatus.CREATED).body(document);
    }

    /**
     * Lấy danh sách tài liệu của user hiện tại.
     *
     * Endpoint: GET /api/ai/documents
     * Security: Chỉ user sở hữu tài liệu hoặc ADMIN.
     */
    @GetMapping("")
    public ResponseEntity<List<DocumentResponse>> getMyDocuments() {

        // Lấy email từ SecurityContext
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Long userId = userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        List<DocumentResponse> documents = ingestionService.getUserDocuments(userId);

        return ResponseEntity.ok(documents);
    }

    /**
     * Lấy chi tiết tài liệu theo id (chỉ owner hoặc ADMIN).
     *
     * Endpoint: GET /api/ai/documents/{id}
     * Security: Kiểm tra quyền sở hữu.
     */
    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> getDocument(
            @PathVariable Long id
    ) {

        // Lấy email từ SecurityContext
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Long userId = userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        DocumentResponse document = ingestionService.getDocument(id, userId, false);

        return ResponseEntity.ok(document);
    }

    /**
     * Xóa tài liệu (chỉ owner hoặc ADMIN).
     *
     * Endpoint: DELETE /api/ai/documents/{id}
     * Security: Kiểm tra quyền sở hữu.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable Long id
    ) {

        // Lấy email từ SecurityContext
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        Long userId = userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        ingestionService.deleteDocument(id, userId, false);

        return ResponseEntity.noContent().build();
    }
}