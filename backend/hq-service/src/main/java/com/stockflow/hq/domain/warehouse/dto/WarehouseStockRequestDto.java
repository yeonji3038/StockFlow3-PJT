package com.stockflow.hq.domain.warehouse.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class WarehouseStockRequestDto {

    @NotNull(message = "창고 ID는 필수입니다.")
    private Long warehouseId;

    @NotNull(message = "상품 옵션 ID는 필수입니다.")
    private Long productOptionId;

    @Min(value = 0, message = "수량은 0 이상이어야 합니다.")
    private int quantity;
}