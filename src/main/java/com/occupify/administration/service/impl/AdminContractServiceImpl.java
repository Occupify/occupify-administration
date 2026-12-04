package com.occupify.administration.service.impl;

import com.occupify.administration.controller.ResponseFactory;
import com.occupify.administration.dto.base.PageResponse;
import com.occupify.administration.dto.request.AdminContractFilterRequest;
import com.occupify.administration.dto.response.AdminContractCancellationResponse;
import com.occupify.administration.dto.response.AdminContractDetailResponse;
import com.occupify.administration.dto.response.AdminContractPartyResponse;
import com.occupify.administration.dto.response.AdminContractResponse;
import com.occupify.administration.entity.CancellationContract;
import com.occupify.administration.entity.Contract;
import com.occupify.administration.entity.User;
import com.occupify.administration.exception.AdminErrorCode;
import com.occupify.administration.exception.AdminException;
import com.occupify.administration.repository.CancellationContractRepository;
import com.occupify.administration.repository.ContractRepository;
import com.occupify.administration.service.AdminContractService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminContractServiceImpl implements AdminContractService {

  private final ContractRepository contractRepository;
  private final CancellationContractRepository cancellationContractRepository;
  private final ResponseFactory responseFactory;

  @Override
  public PageResponse<AdminContractResponse> getContracts(
      AdminContractFilterRequest filter, Pageable pageable) {
    log.info("[Admin] Querying contracts with filter: {}, pageable: {}", filter, pageable);

    Specification<Contract> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.isNull(root.get("deletedAt")));

          if (filter != null) {
            if (StringUtils.hasText(filter.keyword())) {
              String trimmed = filter.keyword().trim();
              String pattern = "%" + trimmed.toLowerCase() + "%";
              Join<Contract, User> employerJoin = root.join("employer", JoinType.LEFT);
              Join<Contract, User> employeeJoin = root.join("employee", JoinType.LEFT);

              List<Predicate> keywordPredicates = new ArrayList<>();
              keywordPredicates.add(cb.like(cb.lower(root.get("title")), pattern));
              keywordPredicates.add(cb.like(cb.lower(root.get("role")), pattern));
              keywordPredicates.add(cb.like(cb.lower(root.get("freelancerEmail")), pattern));
              keywordPredicates.add(cb.like(cb.lower(employerJoin.get("fullName")), pattern));
              keywordPredicates.add(cb.like(cb.lower(employerJoin.get("email")), pattern));
              keywordPredicates.add(cb.like(cb.lower(employeeJoin.get("fullName")), pattern));
              keywordPredicates.add(cb.like(cb.lower(employeeJoin.get("email")), pattern));

              try {
                UUID parsedId = UUID.fromString(trimmed);
                keywordPredicates.add(cb.equal(root.get("id"), parsedId));
              } catch (IllegalArgumentException ignored) {
                // Keyword is not a UUID
              }

              predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }

            if (filter.status() != null) {
              predicates.add(cb.equal(root.get("status"), filter.status()));
            }

            if (filter.employerId() != null) {
              predicates.add(cb.equal(root.get("employer").get("id"), filter.employerId()));
            }

            if (filter.employeeId() != null) {
              predicates.add(cb.equal(root.get("employee").get("id"), filter.employeeId()));
            }
          }

          return cb.and(predicates.toArray(new Predicate[0]));
        };

    Page<Contract> contractPage = contractRepository.findAll(spec, pageable);

    List<AdminContractResponse> content =
        contractPage.getContent().stream().map(this::toAdminContractResponse).toList();

    return responseFactory.createPageResponse(
        "Contracts retrieved successfully",
        content,
        contractPage.getNumber(),
        contractPage.getSize(),
        contractPage.getTotalElements(),
        contractPage.getTotalPages());
  }

  @Override
  public AdminContractDetailResponse getContractDetail(UUID id) {
    log.info("[Admin] Fetching contract details for id: {}", id);

    Contract contract =
        contractRepository
            .findById(id)
            .filter(c -> c.getDeletedAt() == null)
            .orElseThrow(
                () ->
                    new AdminException(
                        AdminErrorCode.CONTRACT_NOT_FOUND, "Contract not found with id: " + id));

    List<AdminContractCancellationResponse> cancellations =
        cancellationContractRepository.findByContractId(id).stream()
            .map(this::toCancellationResponse)
            .toList();

    return new AdminContractDetailResponse(
        contract.getId(),
        contract.getJobId(),
        contract.getTitle(),
        contract.getRole(),
        contract.getMessage(),
        toPartyResponse(contract.getEmployer()),
        toPartyResponse(contract.getEmployee()),
        contract.getFreelancerEmail(),
        contract.getAgreedRate(),
        contract.getSalaryType(),
        contract.getStatus(),
        contract.getPaymentStatus(),
        contract.getSourceType(),
        contract.getSourceId(),
        contract.getStartedAt(),
        contract.getFinishedAt(),
        contract.getCreatedAt(),
        cancellations);
  }

  private AdminContractResponse toAdminContractResponse(Contract contract) {
    return new AdminContractResponse(
        contract.getId(),
        contract.getJobId(),
        contract.getTitle(),
        contract.getRole(),
        toPartyResponse(contract.getEmployer()),
        toPartyResponse(contract.getEmployee()),
        contract.getFreelancerEmail(),
        contract.getAgreedRate(),
        contract.getSalaryType(),
        contract.getStatus(),
        contract.getPaymentStatus(),
        contract.getSourceType(),
        contract.getStartedAt(),
        contract.getFinishedAt(),
        contract.getCreatedAt());
  }

  private AdminContractPartyResponse toPartyResponse(User user) {
    if (user == null) {
      return null;
    }
    return new AdminContractPartyResponse(
        user.getId(),
        user.getEmail(),
        user.getFullName(),
        user.getAvatarUrl(),
        user.getRole() != null ? user.getRole().name() : null);
  }

  private AdminContractCancellationResponse toCancellationResponse(
      CancellationContract cancellation) {
    User requester = cancellation.getRequestedByUser();
    UUID requesterId = requester != null ? requester.getId() : null;
    String requesterName = requester != null ? requester.getFullName() : null;
    return new AdminContractCancellationResponse(
        cancellation.getId(),
        requesterId,
        requesterName,
        cancellation.getReason(),
        cancellation.getStatus());
  }
}
