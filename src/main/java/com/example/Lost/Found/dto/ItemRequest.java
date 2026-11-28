package com.example.Lost.Found.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.example.Lost.Found.enums.FoundHandling;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record ItemRequest(
        @NotNull ItemType type,
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 2000) String description,
        @NotNull ItemCategory category,
        @NotNull @PastOrPresent LocalDate eventDate,
        LocalTime eventTime,
        @NotBlank @Size(max = 150) String locationText,
        FoundHandling foundHandling,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
        @Size(max = 3) List<@Valid QuestionDto> questions) {}