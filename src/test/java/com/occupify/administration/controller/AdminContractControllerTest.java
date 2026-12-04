package com.occupify.administration.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.occupify.administration.dto.base.PageResponse;
import com.occupify.administration.dto.request.AdminContractFilterRequest;
import com.occupify.administration.dto.response.AdminContractDetailResponse;
import com.occupify.administration.dto.response.AdminContractPartyResponse;
import com.occupify.administration.dto.response.AdminContractResponse;
import com.occupify.administration.enums.ContractStatus;
import com.occupify.administration.enums.SalaryType;
import com.occupify.administration.enums.SourceType;
import com.occupify.administration.enums.UserRole;
import com.occupify.administration.exception.AdminErrorCode;
import com.occupify.administration.exception.AdminException;
import com.occupify.administration.security.AdminContext;
import com.occupify.administration.service.AdminContractService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class AdminContractControllerTest {

  @Mock private AdminContractService adminContractService;

  @Spy private ResponseFactory responseFactory = new ResponseFactory();

  @InjectMocks private AdminContractController controller;

  private AdminContext adminContext;

  @BeforeEach
  void setUp() {
    adminContext = new AdminContext(UUID.randomUUID(), "admin@occupify.app", UserRole.ADMIN);
  }

  @Test
  @DisplayName("GET /admin/contracts - Should return 200 OK with paginated contracts")
  void getContracts_shouldReturnPaginatedContracts() {
    AdminContractFilterRequest filter =
        new AdminContractFilterRequest("Backend", ContractStatus.IN_PROGRESS, null, null);
    Pageable pageable = PageRequest.of(0, 20);

    AdminContractPartyResponse employer =
        new AdminContractPartyResponse(
            UUID.randomUUID(), "employer@example.com", "Employer Co", null, "USER");
    AdminContractPartyResponse employee =
        new AdminContractPartyResponse(
            UUID.randomUUID(), "dev@example.com", "Nguyen Van A", null, "USER");

    AdminContractResponse contractResponse =
        new AdminContractResponse(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "Backend Microservice",
            "Backend Developer",
            employer,
            employee,
            "dev@example.com",
            new BigDecimal("15000000.00"),
            SalaryType.MONTHLY,
            ContractStatus.IN_PROGRESS,
            "ESCROW_LOCKED",
            SourceType.JOB_BID,
            Instant.now(),
            null,
            Instant.now());

    PageResponse<AdminContractResponse> pageResponse =
        new PageResponse<>(
            200,
            "Contracts retrieved successfully",
            List.of(contractResponse),
            new PageResponse.PagingInfo(0, 20, 1, 1));

    when(adminContractService.getContracts(any(), any())).thenReturn(pageResponse);

    ResponseEntity<PageResponse<AdminContractResponse>> response =
        controller.getContracts(filter, pageable, adminContext);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().statusCode()).isEqualTo(200);
    assertThat(response.getBody().data()).hasSize(1);
    assertThat(response.getBody().data().get(0).title()).isEqualTo("Backend Microservice");
  }

  @Test
  @DisplayName("GET /admin/contracts/{id} - Should return contract detail when contract exists")
  void getContractDetail_shouldReturnContractDetail() {
    UUID contractId = UUID.randomUUID();
    AdminContractPartyResponse employer =
        new AdminContractPartyResponse(
            UUID.randomUUID(), "employer@example.com", "Employer Co", null, "USER");
    AdminContractPartyResponse employee =
        new AdminContractPartyResponse(
            UUID.randomUUID(), "dev@example.com", "Nguyen Van A", null, "USER");

    AdminContractDetailResponse detail =
        new AdminContractDetailResponse(
            contractId,
            UUID.randomUUID(),
            "Backend Microservice",
            "Backend Developer",
            "Deliver APIs on schedule",
            employer,
            employee,
            "dev@example.com",
            new BigDecimal("15000000.00"),
            SalaryType.MONTHLY,
            ContractStatus.IN_PROGRESS,
            "ESCROW_LOCKED",
            SourceType.JOB_BID,
            UUID.randomUUID(),
            Instant.now(),
            null,
            Instant.now(),
            Collections.emptyList());

    when(adminContractService.getContractDetail(eq(contractId))).thenReturn(detail);

    var response = controller.getContractDetail(contractId, adminContext);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().data()).isNotNull();
    assertThat(response.getBody().data().id()).isEqualTo(contractId);
    assertThat(response.getBody().data().title()).isEqualTo("Backend Microservice");
  }

  @Test
  @DisplayName("GET /admin/contracts/{id} - Should throw AdminException when contract not found")
  void getContractDetail_shouldThrow_whenContractNotFound() {
    UUID contractId = UUID.randomUUID();
    when(adminContractService.getContractDetail(eq(contractId)))
        .thenThrow(new AdminException(AdminErrorCode.CONTRACT_NOT_FOUND));

    assertThatThrownBy(() -> controller.getContractDetail(contractId, adminContext))
        .isInstanceOf(AdminException.class)
        .hasFieldOrPropertyWithValue("code", AdminErrorCode.CONTRACT_NOT_FOUND.code());
  }
}
