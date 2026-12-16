package com.taskflow.dto.request.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DocumentQueryRequest {

    @NotBlank(message = "Question is required")
    @Size(max = 2000, message = "Question cannot exceed 2000 characters")
    private String question;

    private Integer topK;
}