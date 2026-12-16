package com.taskflow.dto.response.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiTaskGenerationResponse {

    @NotEmpty(message = "Tasks list cannot be empty")
    @Size(max = 50, message = "Generated tasks cannot exceed 50 items")
    @Valid
    private List<AiTaskSuggestion> tasks;
}