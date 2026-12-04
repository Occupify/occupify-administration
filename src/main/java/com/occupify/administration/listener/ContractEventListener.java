package com.occupify.administration.listener;

import com.occupify.administration.entity.Contract;
import com.occupify.administration.entity.SystemAuditLog;
import com.occupify.administration.entity.User;
import com.occupify.administration.enums.ActorRole;
import com.occupify.administration.enums.AuditStatus;
import com.occupify.administration.enums.ContractStatus;
import com.occupify.administration.enums.SalaryType;
import com.occupify.administration.enums.SourceType;
import com.occupify.administration.enums.TargetService;
import com.occupify.administration.enums.UserRole;
import com.occupify.administration.enums.UserStatus;
import com.occupify.administration.event.ContractAcceptedEvent;
import com.occupify.administration.event.ContractCancelledEvent;
import com.occupify.administration.event.ContractCompensationRequestedEvent;
import com.occupify.administration.event.ContractCompletedEvent;
import com.occupify.administration.event.ContractCreatedEvent;
import com.occupify.administration.event.ContractRejectedEvent;
import com.occupify.administration.event.ReviewCreatedEvent;
import com.occupify.administration.repository.ContractRepository;
import com.occupify.administration.repository.SystemAuditLogRepository;
import com.occupify.administration.repository.UserRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Component
@RequiredArgsConstructor
@RabbitListener(queues = "${app.rabbitmq.contract-queue:occupify.administration.contract.queue}")
public class ContractEventListener {

  private final ContractRepository contractRepository;
  private final SystemAuditLogRepository auditLogRepository;
  private final UserRepository userRepository;

  @Transactional
  @RabbitHandler
  public void handleContractCreated(ContractCreatedEvent event) {
    if (event == null || event.contractId() == null) {
      log.warn("[Admin Contract Listener] Received invalid ContractCreatedEvent");
      return;
    }
    log.info(
        "[Admin Contract Listener] Received ContractCreatedEvent for contractId: [{}]. Replica synchronization deferred until acceptance.",
        event.contractId());
    // Do not synchronize contract replica or record audit log at invitation stage
  }

  @Transactional
  @RabbitHandler
  public void handleContractAccepted(ContractAcceptedEvent event) {
    if (event == null || event.contractId() == null || event.employerId() == null) {
      log.warn("[Admin Contract Listener] Received invalid ContractAcceptedEvent: {}", event);
      return;
    }
    log.info(
        "[Admin Contract Listener] Handling ContractAcceptedEvent for contractId: {}, employerId: {}, freelancerId: {}",
        event.contractId(),
        event.employerId(),
        event.freelancerId());

    Contract contract = getOrCreateContract(event);
    if (!StringUtils.hasText(contract.getTitle()) && StringUtils.hasText(event.title())) {
      contract.setTitle(event.title().trim());
    }
    if (contract.getCreatedAt() == null) {
      contract.setCreatedAt(
          event.timestamp() != null ? event.timestamp().toInstant(ZoneOffset.UTC) : Instant.now());
    }
    contract.setStatus(ContractStatus.IN_PROGRESS);
    contract.setStartedAt(Instant.now());
    contractRepository.save(contract);

    User freelancer =
        event.freelancerId() != null
            ? userRepository.findById(event.freelancerId()).orElse(null)
            : null;

    SystemAuditLog auditLog =
        SystemAuditLog.builder()
            .id(UUID.randomUUID())
            .actor(freelancer)
            .actorRole(ActorRole.EMPLOYEE)
            .action("CONTRACT_ACCEPTED")
            .targetService(TargetService.CORE)
            .targetEntity("CONTRACT")
            .targetId(event.contractId().toString())
            .status(AuditStatus.SUCCESS)
            .createdAt(Instant.now())
            .build();
    auditLogRepository.save(auditLog);

    log.info(
        "[Admin Contract Listener] Successfully updated contract [{}] to IN_PROGRESS and recorded audit log",
        event.contractId());
  }

  @Transactional
  @RabbitHandler
  public void handleContractRejected(ContractRejectedEvent event) {
    log.info(
        "[Admin Contract Listener] Handling ContractRejectedEvent for contractId: {}, reason: {}",
        event.contractId(),
        event.reason());

    contractRepository
        .findById(event.contractId())
        .ifPresent(
            contract -> {
              contract.setStatus(ContractStatus.CANCELLED);
              contract.setFinishedAt(Instant.now());
              contractRepository.save(contract);

              User freelancer =
                  event.freelancerId() != null
                      ? userRepository.findById(event.freelancerId()).orElse(null)
                      : null;

              SystemAuditLog auditLog =
                  SystemAuditLog.builder()
                      .id(UUID.randomUUID())
                      .actor(freelancer)
                      .actorRole(ActorRole.EMPLOYEE)
                      .action("CONTRACT_REJECTED")
                      .targetService(TargetService.CORE)
                      .targetEntity("CONTRACT")
                      .targetId(event.contractId().toString())
                      .status(AuditStatus.SUCCESS)
                      .createdAt(Instant.now())
                      .build();
              auditLogRepository.save(auditLog);

              log.info(
                  "[Admin Contract Listener] Marked contract [{}] as CANCELLED and recorded rejection audit log",
                  event.contractId());
            });
  }

  @Transactional
  @RabbitHandler
  public void handleContractCompensation(ContractCompensationRequestedEvent event) {
    log.warn(
        "[Admin Contract Listener] Handling compensation for contractId: {}, reason: {}",
        event.contractId(),
        event.reason());

    contractRepository
        .findById(event.contractId())
        .ifPresent(
            contract -> {
              contract.setStatus(ContractStatus.CANCELLED);
              contract.setStartedAt(null);
              contractRepository.save(contract);
            });

    SystemAuditLog auditLog =
        SystemAuditLog.builder()
            .id(UUID.randomUUID())
            .actor(null)
            .actorRole(ActorRole.SYSTEM)
            .action("CONTRACT_COMPENSATION_EXECUTED")
            .targetService(TargetService.ADMINISTRATION)
            .targetEntity("CONTRACT")
            .targetId(event.contractId().toString())
            .status(AuditStatus.FAILED)
            .createdAt(Instant.now())
            .build();
    auditLogRepository.save(auditLog);

    log.info(
        "[Admin Contract Listener] Marked contract [{}] as CANCELLED and recorded compensation audit log",
        event.contractId());
  }

  @Transactional
  @RabbitHandler
  public void handleContractCompleted(ContractCompletedEvent event) {
    if (event == null || event.contractId() == null) {
      log.warn("[Admin Contract Listener] Received invalid ContractCompletedEvent");
      return;
    }
    log.info(
        "[Admin Contract Listener] Handling ContractCompletedEvent for contractId: {}",
        event.contractId());

    contractRepository
        .findById(event.contractId())
        .ifPresent(
            contract -> {
              contract.setStatus(ContractStatus.COMPLETED);
              contract.setFinishedAt(Instant.now());
              contractRepository.save(contract);
            });

    User actor =
        event.completedByUserId() != null
            ? userRepository.findById(event.completedByUserId()).orElse(null)
            : null;

    ActorRole actorRole;
    if ("ADMIN".equalsIgnoreCase(event.completedByUserRole())) {
      actorRole = ActorRole.ADMIN;
    } else if ("EMPLOYEE".equalsIgnoreCase(event.completedByUserRole())
        || "FREELANCER".equalsIgnoreCase(event.completedByUserRole())) {
      actorRole = ActorRole.EMPLOYEE;
    } else {
      actorRole = ActorRole.EMPLOYER;
    }

    SystemAuditLog auditLog =
        SystemAuditLog.builder()
            .id(UUID.randomUUID())
            .actor(actor)
            .actorRole(actorRole)
            .action("CONTRACT_COMPLETED")
            .targetService(TargetService.CORE)
            .targetEntity("CONTRACT")
            .targetId(event.contractId().toString())
            .status(AuditStatus.SUCCESS)
            .createdAt(Instant.now())
            .build();
    auditLogRepository.save(auditLog);

    log.info(
        "[Admin Contract Listener] Recorded CONTRACT_COMPLETED audit log for contract [{}]",
        event.contractId());
  }

  @Transactional
  @RabbitHandler
  public void handleContractCancelled(ContractCancelledEvent event) {
    if (event == null || event.contractId() == null) {
      log.warn("[Admin Contract Listener] Received invalid ContractCancelledEvent");
      return;
    }
    log.info(
        "[Admin Contract Listener] Handling ContractCancelledEvent for contractId: {}, reason: {}",
        event.contractId(),
        event.reason());

    contractRepository
        .findById(event.contractId())
        .ifPresent(
            contract -> {
              contract.setStatus(ContractStatus.CANCELLED);
              contract.setFinishedAt(Instant.now());
              contractRepository.save(contract);
            });

    User actor =
        event.cancelledByUserId() != null
            ? userRepository.findById(event.cancelledByUserId()).orElse(null)
            : null;

    ActorRole actorRole;
    if ("ADMIN".equalsIgnoreCase(event.cancelledByRole())) {
      actorRole = ActorRole.ADMIN;
    } else if ("EMPLOYER".equalsIgnoreCase(event.cancelledByRole())) {
      actorRole = ActorRole.EMPLOYER;
    } else {
      actorRole = ActorRole.EMPLOYEE;
    }

    SystemAuditLog auditLog =
        SystemAuditLog.builder()
            .id(UUID.randomUUID())
            .actor(actor)
            .actorRole(actorRole)
            .action("CONTRACT_CANCELLED")
            .targetService(TargetService.CORE)
            .targetEntity("CONTRACT")
            .targetId(event.contractId().toString())
            .status(AuditStatus.SUCCESS)
            .createdAt(Instant.now())
            .build();
    auditLogRepository.save(auditLog);

    log.info(
        "[Admin Contract Listener] Recorded CONTRACT_CANCELLED audit log for contract [{}]",
        event.contractId());
  }

  @Transactional
  @RabbitHandler
  public void handleReviewCreated(ReviewCreatedEvent event) {
    if (event == null || event.reviewId() == null) {
      log.warn("[Admin Contract Listener] Received invalid ReviewCreatedEvent");
      return;
    }
    log.info(
        "[Admin Contract Listener] Handling ReviewCreatedEvent for reviewId: {}, contractId: {}",
        event.reviewId(),
        event.contractId());

    User actor =
        event.reviewerId() != null
            ? userRepository.findById(event.reviewerId()).orElse(null)
            : null;

    ActorRole actorRole = ActorRole.EMPLOYEE;
    Optional<Contract> contractOpt = contractRepository.findById(event.contractId());
    if (contractOpt.isPresent()
        && contractOpt.get().getEmployer() != null
        && contractOpt.get().getEmployer().getId().equals(event.reviewerId())) {
      actorRole = ActorRole.EMPLOYER;
    }

    SystemAuditLog auditLog =
        SystemAuditLog.builder()
            .id(UUID.randomUUID())
            .actor(actor)
            .actorRole(actorRole)
            .action("REVIEW_CREATED")
            .targetService(TargetService.CORE)
            .targetEntity("REVIEW")
            .targetId(event.reviewId().toString())
            .status(AuditStatus.SUCCESS)
            .createdAt(Instant.now())
            .build();
    auditLogRepository.save(auditLog);

    log.info(
        "[Admin Contract Listener] Recorded REVIEW_CREATED audit log for review [{}]",
        event.reviewId());
  }

  private Contract getOrCreateContract(ContractAcceptedEvent event) {
    return contractRepository
        .findById(event.contractId())
        .orElseGet(
            () -> {
              User employer =
                  userRepository
                      .findById(event.employerId())
                      .orElseGet(
                          () ->
                              userRepository.save(
                                  User.builder()
                                      .id(event.employerId())
                                      .email("employer-" + event.employerId() + "@occupify.local")
                                      .fullName("Employer " + event.employerId())
                                      .role(UserRole.USER)
                                      .status(UserStatus.ACTIVE)
                                      .build()));

              User employee = null;
              if (event.freelancerId() != null) {
                employee =
                    userRepository
                        .findById(event.freelancerId())
                        .orElseGet(
                            () ->
                                userRepository.save(
                                    User.builder()
                                        .id(event.freelancerId())
                                        .email(
                                            "freelancer-"
                                                + event.freelancerId()
                                                + "@occupify.local")
                                        .fullName("Freelancer " + event.freelancerId())
                                        .role(UserRole.USER)
                                        .status(UserStatus.ACTIVE)
                                        .build()));
              }

              SalaryType st = SalaryType.FIXED;
              if (event.salaryType() != null) {
                try {
                  st = SalaryType.valueOf(event.salaryType().toUpperCase());
                } catch (Exception ignored) {
                }
              }

              Instant createdAt =
                  event.timestamp() != null
                      ? event.timestamp().toInstant(ZoneOffset.UTC)
                      : Instant.now();

              Contract newContract =
                  Contract.builder()
                      .id(event.contractId())
                      .jobId(event.jobId() != null ? event.jobId() : UUID.randomUUID())
                      .employer(employer)
                      .employee(employee)
                      .title(StringUtils.hasText(event.title()) ? event.title().trim() : null)
                      .freelancerEmail(employee != null ? employee.getEmail() : null)
                      .sourceType(SourceType.JOB_BID)
                      .agreedRate(event.budget())
                      .salaryType(st)
                      .status(ContractStatus.IN_PROGRESS)
                      .paymentStatus("PENDING")
                      .createdAt(createdAt)
                      .build();
              return contractRepository.save(newContract);
            });
  }
}
