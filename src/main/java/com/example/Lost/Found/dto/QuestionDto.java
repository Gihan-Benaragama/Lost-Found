package com.example.Lost.Found.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuestionDto(
        @NotBlank @Size(max = 200) String question,
        @NotBlank @Size(max = 200) String answer) {}
