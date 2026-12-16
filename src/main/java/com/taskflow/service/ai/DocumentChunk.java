package com.taskflow.service.ai;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChunk {

    private String id;
    private Long documentId;
    private Long userId;
    private String documentTitle;
    private String content;
    private List<Double> embedding;
    private Integer chunkIndex;
}