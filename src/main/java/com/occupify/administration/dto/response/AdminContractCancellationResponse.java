package com.occupify.administration.dto.response;

import com.occupify.administration.enums.CancellationStatus;
import java.util.UUID;

public record AdminContractCancellationResponse(
    UUID id,
    UUID requestedByUserId,
    String requestedByName,
    String reason,
    CancellationStatus status) {}
