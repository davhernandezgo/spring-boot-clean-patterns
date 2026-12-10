package com.davhernandezgo.cleanpatterns.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ShipOrderRequest(
    @NotBlank(message = "Carrier is required")
    String carrier,
    @NotBlank(message = "Tracking number is required")
    String trackingNumber
) {}
