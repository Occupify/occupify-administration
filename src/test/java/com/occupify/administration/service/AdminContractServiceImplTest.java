package com.occupify.administration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.occupify.administration.controller.ResponseFactory;
import com.occupify.administration.dto.base.PageResponse;
import com.occupify.administration.dto.request.AdminContractFilterRequest;
import com.occupify.administration.dto.response.AdminContractDetailResponse;
import com.occupify.administration.dto.response.AdminContractResponse;
import com.occupify.administration.entity.CancellationContract;
import com.occupify.administration.entity.Contract;
import com.occupify.administration.entity.User;
import com.occupify.administration.enums.CancellationStatus;
import com.occupify.administration.enums.ContractStatus;
import com.occupify.administration.enums.SalaryType;
import com.occupify.administration.enums.SourceType;
import com.occupify.administration.enums.UserRole;
import com.occupify.administration.enums.UserStatus;
import com.occupify.administration.exception.AdminErrorCode;
import com.occupify.administration.exception.AdminException;
import com.occupify.administration.repository.CancellationContractRepository;
import com.occupify.administration.repository.ContractRepository;
import com.occupify.administration.service.impl.AdminContractServiceImpl;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class AdminContractServiceImplTest {

  @Mock private ContractRepository contractRepository;

  @Mock private CancellationContractRepository cancellationContractRepository;

  @Spy private ResponseFactory responseFactory = new ResponseFactory();

  @InjectMocks private AdminContractServiceImpl service;

  private User employer;
  private User employee;
  private Contract contract;

  @BeforeEach
  void setUp() {
    employer =
        User.builder()
            .id(UUID.randomUUID())
            .email("employer@occupify.vn")
            .fullName("Le Thi Hoa")
            .role(UserRole.USER)
            .status(UserStatus.ACTIVE)
            .createdAt(Instant.now())
            .build();

    employee =
        User.builder()
            .id(UUID.randomUUID())
            .email("freelancer@occupify.vn")
            .fullName("Nguyen Minh Khoa")
            .role(UserRole.USER)
            .status(UserStatus.ACTIVE)
            .createdAt(Instant.now())
            .build();

    contract =
        Contract.builder()
            .id(UUID.randomUUID())
            .jobId(UUID.randomUUID())
            .employer(employer)
            .employee(employee)
            .title("Frontend Developer - Mobile App")
            .role("Frontend Developer")
            .freelancerEmail("freelancer@occupify.vn")
            .message("Monthly retainer contract")
            .sourceType(SourceType.JOB_BID)
            .sourceId(UUID.randomUUID())
            .agreedRate(new BigDecimal("15000000.00"))
            .salaryType(SalaryType.MONTHLY)
            .status(ContractStatus.IN_PROGRESS)
            .paymentStatus("ESCROW_LOCKED")
            .startedAt(Instant.now())
            .createdAt(Instant.now())
            .build();
  }

  @Test
  @DisplayName("getContracts - Should return paginated contracts mapped to response DTOs")
  @SuppressWarnings("unchecked")
  void getContracts_shouldReturnPaginatedContracts() {
    Pageable pageable = PageRequest.of(0, 20);
    Page<Contract> page = new PageImpl<>(List.of(contract), pageable, 1);

    when(contractRepository.findAll(any(Specification.class), any(Pageable.class)))
        .thenReturn(page);

    PageResponse<AdminContractResponse> result =
        service.getContracts(
            new AdminContractFilterRequest("Frontend", ContractStatus.IN_PROGRESS, null, null),
            pageable);

    assertThat(result.statusCode()).isEqualTo(200);
    assertThat(result.data()).hasSize(1);
    AdminContractResponse item = result.data().get(0);
    assertThat(item.id()).isEqualTo(contract.getId());
    assertThat(item.title()).isEqualTo("Frontend Developer - Mobile App");
    assertThat(item.employer().fullName()).isEqualTo("Le Thi Hoa");
    assertThat(item.employee().fullName()).isEqualTo("Nguyen Minh Khoa");
    assertThat(item.status()).isEqualTo(ContractStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("getContractDetail - Should return full contract detail with cancellations")
  void getContractDetail_shouldReturnDetailWithCancellations() {
    CancellationContract cancellation =
        CancellationContract.builder()
            .id(UUID.randomUUID())
            .contract(contract)
            .requestedByUser(employer)
            .reason("Scope changed")
            .status(CancellationStatus.PENDING)
            .build();

    when(contractRepository.findById(contract.getId())).thenReturn(Optional.of(contract));
    when(cancellationContractRepository.findByContractId(contract.getId()))
        .thenReturn(List.of(cancellation));

    AdminContractDetailResponse detail = service.getContractDetail(contract.getId());

    assertThat(detail.id()).isEqualTo(contract.getId());
    assertThat(detail.message()).isEqualTo("Monthly retainer contract");
    assertThat(detail.cancellations()).hasSize(1);
    assertThat(detail.cancellations().get(0).requestedByName()).isEqualTo("Le Thi Hoa");
    assertThat(detail.cancellations().get(0).reason()).isEqualTo("Scope changed");
  }

  @Test
  @DisplayName(
      "getContractDetail - Should throw CONTRACT_NOT_FOUND for missing or deleted contract")
  void getContractDetail_shouldThrowWhenNotFoundOrDeleted() {
    UUID missingId = UUID.randomUUID();
    when(contractRepository.findById(missingId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getContractDetail(missingId))
        .isInstanceOf(AdminException.class)
        .hasFieldOrPropertyWithValue("code", AdminErrorCode.CONTRACT_NOT_FOUND.code());

    contract.setDeletedAt(Instant.now());
    when(contractRepository.findById(contract.getId())).thenReturn(Optional.of(contract));

    assertThatThrownBy(() -> service.getContractDetail(contract.getId()))
        .isInstanceOf(AdminException.class)
        .hasFieldOrPropertyWithValue("code", AdminErrorCode.CONTRACT_NOT_FOUND.code());
  }
}
