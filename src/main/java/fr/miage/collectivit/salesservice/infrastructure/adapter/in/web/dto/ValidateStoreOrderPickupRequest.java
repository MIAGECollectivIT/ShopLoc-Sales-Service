package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

@Schema(
    description = "Merchant request payload to validate order readiness and set pickup deadline")
public record ValidateStoreOrderPickupRequest(
    @Schema(
            description = "Mandatory date and time deadline for customer pickup (ISO-8601 Instant)",
            example = "2026-12-08T18:00:00Z")
        @NotNull(message = "La date et l'heure limite de retrait sont obligatoires")
        Instant pickupDeadline) {}
