package com.example.Lost.Found.dto;

import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemType;

import java.time.LocalDate;

public record MapPin(Long id, ItemType type, String title, ItemCategory category,
                     String locationText, LocalDate eventDate, double latitude, double longitude) {}