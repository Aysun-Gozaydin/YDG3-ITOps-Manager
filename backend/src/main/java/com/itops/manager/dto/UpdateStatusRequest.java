package com.itops.manager.dto;

import com.itops.manager.entity.AccountStatus;
import jakarta.validation.constraints.NotNull;

/** Yalnızca ACTIVE veya DISABLED kabul edilir; PENDING'e geri dönülmez. */
public record UpdateStatusRequest(@NotNull(message = "Durum zorunludur") AccountStatus status) {
}
