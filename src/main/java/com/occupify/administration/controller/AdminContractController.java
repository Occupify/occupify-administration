package com.occupify.administration.controller;

import com.occupify.administration.config.OpenApiConfig;
import com.occupify.administration.dto.base.PageResponse;
import com.occupify.administration.dto.base.SingleResponse;
import com.occupify.administration.dto.request.AdminContractFilterRequest;
import com.occupify.administration.dto.response.AdminContractDetailResponse;
import com.occupify.administration.dto.response.AdminContractResponse;
import com.occupify.administration.security.AdminContext;
import com.occupify.administration.security.AuthenticatedAdmin;
import com.occupify.administration.service.AdminContractService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/admin/contracts")
@Tag(
    name = "Contracts",
    description = "Endpoints for platform-wide contract oversight and auditing")
public class AdminContractController extends AbstractBaseController {

  private final AdminContractService adminContractService;

  public AdminContractController(AdminContractService adminContractService) {
    this.adminContractService = adminContractService;
  }

  @GetMapping
  @Operation(
      summary = "View and filter contracts",
      description =
          "Retrieves a paginated list of platform contracts with filtering by keyword, status, employer, and employee",
      security = @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME))
  public ResponseEntity<PageResponse<AdminContractResponse>> getContracts(
      @ParameterObject AdminContractFilterRequest filter,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      @Parameter(hidden = true) @AuthenticatedAdmin AdminContext adminContext) {
    log.info(
        "[GET /admin/contracts] Admin [{}] querying contracts with filter: {}",
        adminContext.adminId(),
        filter);
    PageResponse<AdminContractResponse> response =
        adminContractService.getContracts(filter, pageable);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}")
  @Operation(
      summary = "View contract detail",
      description =
          "Retrieves full contract details including parties, payment terms, and cancellation requests",
      security = @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME))
  public ResponseEntity<SingleResponse<AdminContractDetailResponse>> getContractDetail(
      @PathVariable("id") UUID id,
      @Parameter(hidden = true) @AuthenticatedAdmin AdminContext adminContext) {
    log.info(
        "[GET /admin/contracts/{}] Admin [{}] fetching contract detail",
        id,
        adminContext.adminId());
    AdminContractDetailResponse response = adminContractService.getContractDetail(id);
    return successSingle(response, "Contract details retrieved successfully");
  }
}
