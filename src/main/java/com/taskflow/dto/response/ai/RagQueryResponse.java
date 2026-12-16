package com.taskflow.dto.response.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RagQueryResponse {

    private String answer;
    private List<SourceReference> sources;
    private LocalDateTime timestamp;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SourceReference {
        private Long documentId;
        private String documentTitle;
        private String excerpt;
        private Double similarityScore;
    }
}