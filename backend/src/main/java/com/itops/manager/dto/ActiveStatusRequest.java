package com.itops.manager.dto;

import jakarta.validation.constraints.NotNull;

/** PATCH .../status gövdesi (departman ve çalışan): {"active": true|false}. Fiziksel silme yoktur. */
public record ActiveStatusRequest(@NotNull(message = "Aktiflik durumu zorunludur") Boolean active) {
}
