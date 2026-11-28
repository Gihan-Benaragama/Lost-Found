package com.example.Lost.Found.dto;

import jakarta.validation.constraints.NotNull;

public record PreferencesRequest(@NotNull Boolean emailEnabled) {}
