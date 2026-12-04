package com.occupify.administration.dto.response;

import com.occupify.administration.enums.ContractStatus;
import com.occupify.administration.enums.SalaryType;
import com.occupify.administration.enums.SourceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminContractResponse(
    UUID id,
    UUID jobId,
    String title,
    String role,
    AdminContractPartyResponse employer,
    AdminContractPartyResponse employee,
    String freelancerEmail,
    BigDecimal agreedRate,
    SalaryType salaryType,
    ContractStatus status,
    String paymentStatus,
    SourceType sourceType,
    Instant startedAt,
    Instant finishedAt,
    Instant createdAt) {}
