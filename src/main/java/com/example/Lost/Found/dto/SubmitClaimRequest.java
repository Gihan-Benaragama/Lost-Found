package com.example.Lost.Found.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SubmitClaimRequest(
        @NotNull @Size(min = 1, max = 3) List<@Valid AnswerInput> answers,
        @Size(max = 1000) String message) {}
