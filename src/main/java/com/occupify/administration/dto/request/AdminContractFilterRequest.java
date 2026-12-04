package com.occupify.administration.dto.request;

import com.occupify.administration.enums.ContractStatus;
import java.util.UUID;

public record AdminContractFilterRequest(
    String keyword, ContractStatus status, UUID employerId, UUID employeeId) {}
