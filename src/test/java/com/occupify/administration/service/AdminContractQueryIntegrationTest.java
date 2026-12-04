package com.occupify.administration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.occupify.administration.repository.UserRepository;
import com.occupify.administration.service.impl.AdminContractServiceImpl;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import({AdminContractServiceImpl.class, ResponseFactory.class})
class AdminContractQueryIntegrationTest {

  @Autowired private UserRepository userRepository;
  @Autowired private ContractRepository contractRepository;
  @Autowired private CancellationContractRepository cancellationContractRepository;
  @Autowired private AdminContractService adminContractService;

  private User employer;
  private User freelancer;
  private Contract activeContract;
  private Contract pendingContract;
  private Contract deletedContract;

  @BeforeEach
  void setUp() {
    employer =
        userRepository.save(
            User.builder()
                .id(UUID.randomUUID())
                .email("client@occupify.vn")
                .fullName("Tran Thi Client")
                .role(UserRole.USER)
                .status(UserStatus.ACTIVE)
                .createdAt(Instant.now())
                .build());

    freelancer =
        userRepository.save(
            User.builder()
                .id(UUID.randomUUID())
                .email("dev@occupify.vn")
                .fullName("Nguyen Van Dev")
                .role(UserRole.USER)
                .status(UserStatus.ACTIVE)
                .createdAt(Instant.now())
                .build());

    activeContract =
        contractRepository.save(
            Contract.builder()
                .id(UUID.randomUUID())
                .jobId(UUID.randomUUID())
                .employer(employer)
                .employee(freelancer)
                .title("Spring Boot Microservices")
                .role("Backend Engineer")
                .freelancerEmail(freelancer.getEmail())
                .message("Deliver milestone 1")
                .sourceType(SourceType.JOB_BID)
                .agreedRate(new BigDecimal("20000000.00"))
                .salaryType(SalaryType.MONTHLY)
                .status(ContractStatus.IN_PROGRESS)
                .paymentStatus("ESCROW_LOCKED")
                .startedAt(Instant.now())
                .createdAt(Instant.now())
                .build());

    pendingContract =
        contractRepository.save(
            Contract.builder()
                .id(UUID.randomUUID())
                .jobId(UUID.randomUUID())
                .employer(employer)
                .employee(null)
                .title("Design System Audit")
                .role("UI Designer")
                .freelancerEmail("pending@occupify.vn")
                .sourceType(SourceType.DIRECT_OFFER)
                .agreedRate(new BigDecimal("10000000.00"))
                .salaryType(SalaryType.FIXED)
                .status(ContractStatus.PENDING)
                .paymentStatus("PENDING")
                .build());

    deletedContract =
        contractRepository.save(
            Contract.builder()
                .id(UUID.randomUUID())
                .jobId(UUID.randomUUID())
                .employer(employer)
                .employee(freelancer)
                .title("Deleted Contract")
                .status(ContractStatus.CANCELLED)
                .deletedAt(Instant.now())
                .build());

    cancellationContractRepository.save(
        CancellationContract.builder()
            .id(UUID.randomUUID())
            .contract(activeContract)
            .requestedByUser(employer)
            .reason("Timeline update")
            .status(CancellationStatus.PENDING)
            .build());
  }

  @Test
  @DisplayName(
      "Should filter contracts with JPA Specification, exclude deleted, and match UUID/text")
  void getContracts_executesSpecificationAgainstH2() {
    var pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

    PageResponse<AdminContractResponse> all = adminContractService.getContracts(null, pageable);
    assertThat(all.data()).hasSize(2);
    assertThat(all.data())
        .extracting(AdminContractResponse::id)
        .containsExactlyInAnyOrder(activeContract.getId(), pendingContract.getId());
    assertThat(all.data()).allSatisfy(c -> assertThat(c.createdAt()).isNotNull());

    PageResponse<AdminContractResponse> byPendingStatus =
        adminContractService.getContracts(
            new AdminContractFilterRequest(null, ContractStatus.PENDING, null, null), pageable);
    assertThat(byPendingStatus.data()).hasSize(1);
    assertThat(byPendingStatus.data().get(0).id()).isEqualTo(pendingContract.getId());

    PageResponse<AdminContractResponse> byEmployerName =
        adminContractService.getContracts(
            new AdminContractFilterRequest("client", null, null, null), pageable);
    assertThat(byEmployerName.data()).hasSize(2);

    PageResponse<AdminContractResponse> byExactUuid =
        adminContractService.getContracts(
            new AdminContractFilterRequest(activeContract.getId().toString(), null, null, null),
            pageable);
    assertThat(byExactUuid.data()).hasSize(1);
    assertThat(byExactUuid.data().get(0).id()).isEqualTo(activeContract.getId());
  }

  @Test
  @DisplayName("Should return contract detail with cancellations and reject soft-deleted contract")
  void getContractDetail_loadsEntityGraphAndRejectsDeleted() {
    AdminContractDetailResponse detail =
        adminContractService.getContractDetail(activeContract.getId());

    assertThat(detail.title()).isEqualTo("Spring Boot Microservices");
    assertThat(detail.employer().fullName()).isEqualTo("Tran Thi Client");
    assertThat(detail.employee().fullName()).isEqualTo("Nguyen Van Dev");
    assertThat(detail.cancellations()).hasSize(1);
    assertThat(detail.cancellations().get(0).requestedByName()).isEqualTo("Tran Thi Client");

    assertThatThrownBy(() -> adminContractService.getContractDetail(deletedContract.getId()))
        .isInstanceOf(AdminException.class)
        .hasFieldOrPropertyWithValue("code", AdminErrorCode.CONTRACT_NOT_FOUND.code());
  }
}
