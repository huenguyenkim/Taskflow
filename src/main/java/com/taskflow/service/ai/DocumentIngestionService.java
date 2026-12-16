package com.taskflow.service.ai;

import com.taskflow.dto.request.ai.DocumentUploadRequest;
import com.taskflow.dto.response.ai.DocumentResponse;
import com.taskflow.entity.User;
import com.taskflow.exception.BadRequestException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private final EmbeddingClient embeddingClient;
    private final UserRepository userRepository;

    // In-memory vector store (no DB migration yet; can be replaced by pgvector later)
    private final Map<Long, DocumentResponse> documentStore = new ConcurrentHashMap<>();
    private final Map<String, DocumentChunk> chunkStore = new ConcurrentHashMap<>();
    private final Map<Long, List<String>> documentChunks = new ConcurrentHashMap<>(); // documentId -> chunkIds
    private final Map<Long, List<String>> userDocuments = new ConcurrentHashMap<>(); // userId -> documentIds

    private final AtomicLong documentIdCounter = new AtomicLong(1);
    private final AtomicLong chunkIdCounter = new AtomicLong(1);

    @Value("${rag.chunk.size:500}")
    private int chunkSize;

    @Value("${rag.chunk.overlap:50}")
    private int chunkOverlap;

    /**
     * Upload document, extract text, chunk, embed, and store.
     */
    @Transactional
    public DocumentResponse uploadDocument(DocumentUploadRequest request, String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        Long documentId = documentIdCounter.getAndIncrement();

        // 1. Chunk the content
        List<String> chunks = chunkText(request.getContent());

        // 2. Generate embeddings for each chunk
        List<DocumentChunk> documentChunksList = new ArrayList<>();
        List<String> chunkIds = new ArrayList<>();

        for (int i = 0; i < chunks.size(); i++) {
            String chunkContent = chunks.get(i);
            String chunkId = "chunk-" + chunkIdCounter.getAndIncrement();

            List<Double> embedding = embeddingClient.embed(chunkContent);

            DocumentChunk chunk = new DocumentChunk(
                    chunkId,
                    documentId,
                    user.getId(),
                    request.getTitle(),
                    chunkContent,
                    embedding,
                    i
            );

            chunkStore.put(chunkId, chunk);
            chunkIds.add(chunkId);
            documentChunksList.add(chunk);

            log.debug("Embedded chunk {} for document {}", i, documentId);
        }

        documentChunks.put(documentId, chunkIds);

        // 3. Store document metadata
        DocumentResponse document = new DocumentResponse(
                documentId,
                request.getTitle(),
                request.getDocumentType(),
                chunks.size(),
                LocalDateTime.now(),
                LocalDateTime.now(),
                user.getId(),
                user.getDisplayUsername()
        );

        documentStore.put(documentId, document);

        // 4. Track user documents
        userDocuments.computeIfAbsent(user.getId(), k -> new ArrayList<>()).add(documentId);

        log.info("Document uploaded: id={} title={} userId={} chunks={}",
                documentId, request.getTitle(), user.getId(), chunks.size());

        return document;
    }

    /**
     * Chia văn bản thành các đoạn nhỏ có overlap.
     */
    private List<String> chunkText(String content) {

        List<String> chunks = new ArrayList<>();

        if (content == null || content.isBlank()) {
            return chunks;
        }

        int start = 0;
        int contentLength = content.length();

        while (start < contentLength) {
            int end = Math.min(start + chunkSize, contentLength);

            // Try to break at sentence boundary
            if (end < contentLength) {
                int lastPeriod = content.lastIndexOf('.', end);
                int lastNewline = content.lastIndexOf('\n', end);
                int breakPoint = Math.max(lastPeriod, lastNewline);

                if (breakPoint > start && breakPoint < end) {
                    end = breakPoint + 1;
                }
            }

            String chunk = content.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }

            start = end - chunkOverlap;
            if (start < 0) {
                start = 0;
            }
            if (start >= contentLength) {
                break;
            }
        }

        return chunks;
    }

    /**
     * Lấy danh sách tài liệu của user hiện tại.
     */
    public List<DocumentResponse> getUserDocuments(Long userId) {

        List<String> docIds = userDocuments.getOrDefault(userId, Collections.emptyList());
        List<DocumentResponse> result = new ArrayList<>();

        for (String docId : docIds) {
            DocumentResponse doc = documentStore.get(Long.parseLong(docId));
            if (doc != null) {
                result.add(doc);
            }
        }

        return result;
    }

    /**
     * Lấy chi tiết tài liệu theo id (chỉ owner hoặc ADMIN).
     */
    public DocumentResponse getDocument(Long documentId, Long userId, boolean isAdmin) {

        DocumentResponse document = documentStore.get(documentId);
        if (document == null) {
            throw new ResourceNotFoundException("Document", "id", documentId);
        }

        if (!isAdmin && !document.getUserId().equals(userId)) {
            throw new BadRequestException("Bạn không có quyền truy cập tài liệu này");
        }

        return document;
    }

    /**
     * Xóa tài liệu của user (chỉ owner hoặc ADMIN).
     */
    @Transactional
    public void deleteDocument(Long documentId, Long userId, boolean isAdmin) {

        DocumentResponse document = documentStore.get(documentId);
        if (document == null) {
            throw new ResourceNotFoundException("Document", "id", documentId);
        }

        if (!isAdmin && !document.getUserId().equals(userId)) {
            throw new BadRequestException("Bạn không có quyền xóa tài liệu này");
        }

        // Xóa chunks
        List<String> chunkIds = documentChunks.remove(documentId);
        if (chunkIds != null) {
            for (String chunkId : chunkIds) {
                chunkStore.remove(chunkId);
            }
        }

        // Xóa document metadata
        documentStore.remove(documentId);

        // Xóa khỏi user documents
        List<String> userDocIds = userDocuments.get(userId);
        if (userDocIds != null) {
            userDocIds.remove(String.valueOf(documentId));
        }

        log.info("Document deleted: id={} userId={}", documentId, userId);
    }

    /**
     * Lấy tất cả chunks của user (dùng cho similarity search).
     */
    public List<DocumentChunk> getUserChunks(Long userId) {

        List<String> docIds = userDocuments.getOrDefault(userId, Collections.emptyList());
        List<DocumentChunk> result = new ArrayList<>();

        for (String docId : docIds) {
            List<String> chunkIds = documentChunks.get(Long.parseLong(docId));
            if (chunkIds != null) {
                for (String chunkId : chunkIds) {
                    DocumentChunk chunk = chunkStore.get(chunkId);
                    if (chunk != null) {
                        result.add(chunk);
                    }
                }
            }
        }

        return result;
    }

    public Map<Long, DocumentResponse> getDocumentStore() {
        return documentStore;
    }
}