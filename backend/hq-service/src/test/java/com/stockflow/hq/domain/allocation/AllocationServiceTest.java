package com.stockflow.hq.domain.allocation;

import com.stockflow.hq.domain.allocation.entity.Allocation;
import com.stockflow.hq.domain.allocation.entity.AllocationItem;
import com.stockflow.hq.domain.allocation.entity.AllocationStatus;
import com.stockflow.hq.domain.allocation.repository.AllocationItemRepository;
import com.stockflow.hq.domain.allocation.repository.AllocationRepository;
import com.stockflow.hq.domain.allocation.service.AllocationService;
import com.stockflow.hq.domain.product.entity.ProductOption;
import com.stockflow.hq.domain.product.repository.ProductOptionRepository;
import com.stockflow.hq.domain.stockhistory.service.StockHistoryService;
import com.stockflow.hq.domain.store.entity.Store;
import com.stockflow.hq.domain.store.repository.StoreRepository;
import com.stockflow.hq.domain.store.repository.StoreStockRepository;
import com.stockflow.hq.domain.user.entity.User;
import com.stockflow.hq.domain.user.repository.UserRepository;
import com.stockflow.hq.domain.warehouse.entity.Warehouse;
import com.stockflow.hq.domain.warehouse.entity.WarehouseStock;
import com.stockflow.hq.domain.warehouse.repository.WarehouseRepository;
import com.stockflow.hq.domain.warehouse.repository.WarehouseStockRepository;
import com.stockflow.hq.global.exception.BusinessException;
import com.stockflow.hq.global.exception.ErrorCode;
import com.stockflow.hq.global.websocket.StockWebSocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AllocationServiceTest {

    @Mock AllocationRepository allocationRepository;
    @Mock AllocationItemRepository allocationItemRepository;
    @Mock WarehouseRepository warehouseRepository;
    @Mock StoreRepository storeRepository;
    @Mock UserRepository userRepository;
    @Mock ProductOptionRepository productOptionRepository;
    @Mock WarehouseStockRepository warehouseStockRepository;
    @Mock StoreStockRepository storeStockRepository;
    @Mock StockHistoryService stockHistoryService;
    @Mock StockWebSocketService stockWebSocketService;
    @InjectMocks AllocationService allocationService;

    private final Warehouse warehouse = Warehouse.builder().id(1L).name("창고").build();
    private final Store store = Store.builder().id(1L).name("매장").build();
    private final User hq = User.builder().id(1L).name("본사").build();
    private final ProductOption option = ProductOption.builder().id(1L).skuCode("SKU").build();
    private WarehouseStock stock;

    @BeforeEach
    void setUp() {
        // 창고 100, 발주 80 승인(예약)된 상태
        stock = WarehouseStock.builder().warehouse(warehouse).productOption(option).quantity(100).build();
        stock.reserve(80);
        when(warehouseStockRepository.findByWarehouseIdAndProductOptionId(1L, 1L)).thenReturn(Optional.of(stock));
        when(userRepository.findById(1L)).thenReturn(Optional.of(hq));
    }

    private Allocation allocation(AllocationStatus status, int... quantities) {
        Allocation allocation = Allocation.builder()
                .id(10L).warehouse(warehouse).store(store).status(status)
                .requestedBy(hq).approvedBy(hq).build();
        List<AllocationItem> items = java.util.Arrays.stream(quantities)
                .mapToObj(q -> AllocationItem.builder()
                        .allocation(allocation).productOption(withProduct()).quantity(q).build())
                .toList();
        when(allocationRepository.findById(10L)).thenReturn(Optional.of(allocation));
        when(allocationItemRepository.findByAllocationId(10L)).thenReturn(items);
        return allocation;
    }

    // 응답 DTO 가 상품명, 사이즈를 읽으므로 채워 둔다
    private ProductOption withProduct() {
        return ProductOption.builder().id(1L).skuCode("SKU")
                .product(com.stockflow.hq.domain.product.entity.Product.builder().id(1L).name("상품").build())
                .size(com.stockflow.hq.domain.size.entity.Size.builder().id(1L).name("M").build())
                .build();
    }

    private void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void 창고_100_발주_80_승인_후_배분_50_승인은_실패() {
        Allocation allocation = allocation(AllocationStatus.REQUESTED, 50);

        assertError(() -> allocationService.approve(10L, 1L), ErrorCode.WAREHOUSE_STOCK_INSUFFICIENT);
        assertThat(allocation.getStatus()).isEqualTo(AllocationStatus.REQUESTED);
        assertThat(stock.getReservedQuantity()).isEqualTo(80);
    }

    @Test
    void 승인하면_실물은_그대로_두고_예약() {
        allocation(AllocationStatus.REQUESTED, 20);

        allocationService.approve(10L, 1L);

        assertThat(stock.getQuantity()).isEqualTo(100);
        assertThat(stock.getReservedQuantity()).isEqualTo(100);
    }

    @Test
    void 같은_상품_두_줄의_합이_가용재고를_넘으면_실패() {
        allocation(AllocationStatus.REQUESTED, 15, 15);

        assertError(() -> allocationService.approve(10L, 1L), ErrorCode.WAREHOUSE_STOCK_INSUFFICIENT);
    }

    @Test
    void 출고하면_실물_차감과_예약_해제() {
        stock.reserve(20);
        allocation(AllocationStatus.APPROVED, 20);

        allocationService.ship(10L);

        assertThat(stock.getQuantity()).isEqualTo(80);
        assertThat(stock.getReservedQuantity()).isEqualTo(80);
    }

    @Test
    void 승인된_배분을_취소하면_예약_해제() {
        stock.reserve(20);
        Allocation allocation = allocation(AllocationStatus.APPROVED, 20);

        allocationService.cancel(10L);

        assertThat(allocation.getStatus()).isEqualTo(AllocationStatus.CANCELLED);
        assertThat(stock.getReservedQuantity()).isEqualTo(80);
    }

    @Test
    void 요청_상태_취소는_예약을_건드리지_않음() {
        allocation(AllocationStatus.REQUESTED, 20);

        allocationService.cancel(10L);

        assertThat(stock.getReservedQuantity()).isEqualTo(80);
    }

    @ParameterizedTest
    @EnumSource(value = AllocationStatus.class, names = {"SHIPPED", "RECEIVED"})
    void 출고한_배분은_취소할_수_없음(AllocationStatus status) {
        Allocation allocation = allocation(status, 20);

        assertError(() -> allocationService.cancel(10L), ErrorCode.ALLOCATION_CANNOT_CANCEL);
        assertThat(allocation.getStatus()).isEqualTo(status);
    }
}
