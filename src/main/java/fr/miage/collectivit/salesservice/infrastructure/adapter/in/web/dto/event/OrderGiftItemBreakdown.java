package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto.event;

import java.util.UUID;

public record OrderGiftItemBreakdown(
    UUID storeUid, UUID giftUid, String giftName, int quantity, int pointsCost) {}
