package com.taskflow.service.ai;

import com.taskflow.dto.request.ai.DocumentQueryRequest;
import com.taskflow.dto.response.ai.RagQueryResponse;
import com.taskflow.entity.User;
import com.taskflow.exception.BadRequestException;
import com.taskflow.exception.ResourceNotFoundException;
import com.taskflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RagQueryService {

    private final DocumentIngestionService ingestionService;
    private final UserRepository userRepository;
    private final ChatClient chatClient;
    private final EmbeddingClient embeddingClient;

    @Value("${rag.similarity.top-k:5}")
    private int topK;

    @Value("${rag.similarity.threshold:0.7}")
    private double similarityThreshold;

    /**
     * RAG query: embed question, similarity search, build context, ask LLM.
     */
    @Transactional(readOnly = true)
    public RagQueryResponse queryDocuments(DocumentQueryRequest request, String email) {

        // 1. Get current user from trusted SecurityContext
        User currentUser = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        Long userId = currentUser.getId();

        // 2. Check if user has any documents
        List<DocumentChunk> userChunks = ingestionService.getUserChunks(userId);
        if (userChunks.isEmpty()) {
            return new RagQueryResponse(
                    "Ban chua tai len tai lieu nao. Vui long tai len tai lieu truoc khi dat cau hoi.",
                    Collections.emptyList(),
                    LocalDateTime.now()
            );
        }

        // 3. Embed the question
        List<Double> questionEmbedding = embeddingClient.embed(request.getQuestion());

        // 4. Compute cosine similarity with all user chunks
        List<ScoredChunk> scoredChunks = new ArrayList<>();
        for (DocumentChunk chunk : userChunks) {
            if (chunk.getEmbedding() == null || chunk.getEmbedding().isEmpty()) {
                continue;
            }
            double similarity = cosineSimilarity(questionEmbedding, chunk.getEmbedding());
            if (similarity >= similarityThreshold) {
                scoredChunks.add(new ScoredChunk(chunk, similarity));
            }
        }

        // 5. Sort by similarity descending and take top-k
        scoredChunks.sort((a, b) -> Double.compare(b.similarity, a.similarity));
        List<ScoredChunk> topChunks = scoredChunks.stream()
                .limit(Math.min(topK, scoredChunks.size()))
                .collect(Collectors.toList());

        // 6. Build context from top chunks
        StringBuilder contextBuilder = new StringBuilder();
        List<RagQueryResponse.SourceReference> sources = new ArrayList<>();

        for (ScoredChunk scored : topChunks) {
            contextBuilder.append("--- Tai lieu: ").append(scored.chunk.getDocumentTitle())
                    .append(" (do tuong dong: ").append(String.format("%.2f", scored.similarity)).append(") ---\n");
            contextBuilder.append(scored.chunk.getContent()).append("\n\n");

            sources.add(new RagQueryResponse.SourceReference(
                    scored.chunk.getDocumentId(),
                    scored.chunk.getDocumentTitle(),
                    scored.chunk.getContent().length() > 200
                            ? scored.chunk.getContent().substring(0, 200) + "..."
                            : scored.chunk.getContent(),
                    scored.similarity
            ));
        // 7. Ask LLM with context (RAG prompt)
        String systemPrompt = """
            Ban la mot tro lai AI tra loi cau hoi dua trên noi dung tai lieu da duoc cung cap.
            Hay tra loi cau hoi nguoi dung CHI duoi thong tin trong ngữ cảnh (context) duoi day.
            Neu thong tin khong co trong ngữ cảnh, hay noi rang khong co thong tin trong tai lieu.
            Tra loi bang tieng Viet.
            Trich xuat nguon tai lieu khi co the.

            Ngữ cảnh:
            {context}
            """;

        String userPrompt = "Cau hoi: " + request.getQuestion();

        String answer;
        try {
            answer = chatClient.prompt()
                    .system(systemPrompt.replace("{context}", context))
                    .user(userPrompt)
                    .call()
                    .content();
        } catch (Exception ex) {
            log.error("RAG LLM error for userId={}", userId, ex);
            throw new BadRequestException("Loi khi goi AI de tao tra loi: " + ex.getMessage());
        }

        log.info("RAG query completed: userId={} question={} sources={}",
                userId, request.getQuestion(), sources.size());

        return new RagQueryResponse(answer, sources, LocalDateTime.now());
    }

    /**
     * Tinh cosine similarity giua hai vector.
     */
    private double cosineSimilarity(List<Double> a, List<Double> b) {

        if (a.size() != b.size()) {
            throw new BadRequestException("Embedding dimensions do not match");
        }

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (int i = 0; i < a.size(); i++) {
            dotProduct += a.get(i) * b.get(i);
            normA += Math.pow(a.get(i), 2);
            normB += Math.pow(b.get(i), 2);
        }

        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }

        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * Helper class de luu chunk kem diem similarity.
     */
    private static class ScoredChunk {

        final DocumentChunk chunk;
        final double similarity;

        ScoredChunk(DocumentChunk chunk, double similarity) {
            this.chunk = chunk;
            this.similarity = similarity;
        }
    }
}
