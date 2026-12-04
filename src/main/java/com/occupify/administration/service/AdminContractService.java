package com.occupify.administration.service;

import com.occupify.administration.dto.base.PageResponse;
import com.occupify.administration.dto.request.AdminContractFilterRequest;
import com.occupify.administration.dto.response.AdminContractDetailResponse;
import com.occupify.administration.dto.response.AdminContractResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AdminContractService {

  PageResponse<AdminContractResponse> getContracts(
      AdminContractFilterRequest filter, Pageable pageable);

  AdminContractDetailResponse getContractDetail(UUID id);
}
