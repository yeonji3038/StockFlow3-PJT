package com.stockflow.hq.domain.allocation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class AllocationRequestDto {

    @NotNull(message = "창고 ID는 필수입니다.")
    private Long warehouseId;

    @NotNull(message = "매장 ID는 필수입니다.")
    private Long storeId;


    @NotEmpty(message = "배분 상세는 필수입니다.")
    private List<@Valid AllocationItemDto> items;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AllocationItemDto {

        @NotNull(message = "상품 옵션 ID는 필수입니다.")
        private Long productOptionId;

        @Positive(message = "수량은 1 이상이어야 합니다.")
        private int quantity;
    }
}