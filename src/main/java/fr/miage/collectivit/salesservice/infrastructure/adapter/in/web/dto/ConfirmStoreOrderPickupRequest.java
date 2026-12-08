package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(
    description =
        "Merchant request payload to confirm in-store Click & Collect pickup using manual code or QR scan")
public record ConfirmStoreOrderPickupRequest(
    @Schema(
            description = "6-character pickup validation code presented by the customer",
            example = "AB12CD",
            requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Le code de retrait est obligatoire.")
        String pickupCode) {}
