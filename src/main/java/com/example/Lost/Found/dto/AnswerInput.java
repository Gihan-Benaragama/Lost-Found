package com.example.Lost.Found.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AnswerInput(@NotNull Long questionId, @NotBlank @Size(max = 300) String answer) {}