package com.stockflow.hq.domain.store.dto;


import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class StoreStockRequestDto {

    private Long storeId;

    private Long productOptionId;

    @NotNull(message = "수량은 필수입니다.")
    private int quantity;

    @Size(max = 200, message = "사유는 200자까지 입력할 수 있습니다.")
    private String reason;
}