package com.itops.manager.dto;

import com.itops.manager.entity.AssetStatus;
import jakarta.validation.constraints.NotNull;

/** PATCH /api/v1/assets/{id}/status: {"status": "AVAILABLE" | "FAULTY" | "RETIRED"}. */
public record AssetStatusRequest(@NotNull(message = "Durum zorunludur") AssetStatus status) {
}
