package com.team03.presentation.maintenance.dto;

import com.team03.domain.RejectType;

public record RejectionRequest(String workerId, RejectType type, String reason) {
}
