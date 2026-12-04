package com.occupify.administration.dto.response;

import java.util.UUID;

public record AdminContractPartyResponse(
    UUID id, String email, String fullName, String avatarUrl, String role) {}
