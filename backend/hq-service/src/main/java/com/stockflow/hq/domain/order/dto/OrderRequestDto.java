package com.stockflow.hq.domain.order.dto;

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
public class OrderRequestDto {

    @NotNull(message = "매장 ID는 필수입니다.")
    private Long storeId;

    private String note;

    @NotEmpty(message = "발주 상세는 필수입니다.")
    private List<@Valid OrderItemDto> items;


    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemDto {

        @NotNull(message = "상품 옵션 ID는 필수입니다.")
        private Long productOptionId;

        @Positive(message = "수량은 1 이상이어야 합니다.")
        private int quantity;
    }
}