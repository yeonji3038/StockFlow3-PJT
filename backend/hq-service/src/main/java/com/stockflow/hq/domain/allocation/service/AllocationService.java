package com.stockflow.hq.domain.allocation.service;

import com.stockflow.hq.domain.allocation.dto.AllocationRequestDto;
import com.stockflow.hq.domain.allocation.dto.AllocationResponseDto;
import com.stockflow.hq.domain.allocation.entity.Allocation;
import com.stockflow.hq.domain.allocation.entity.AllocationItem;
import com.stockflow.hq.domain.allocation.entity.AllocationStatus;
import com.stockflow.hq.domain.allocation.repository.AllocationItemRepository;
import com.stockflow.hq.domain.allocation.repository.AllocationRepository;
import com.stockflow.hq.domain.product.entity.ProductOption;
import com.stockflow.hq.domain.product.repository.ProductOptionRepository;
import com.stockflow.hq.domain.stockhistory.entity.StockHistoryReason;
import com.stockflow.hq.domain.stockhistory.entity.StockHistoryType;
import com.stockflow.hq.domain.stockhistory.service.StockHistoryService;
import com.stockflow.hq.domain.store.entity.Store;
import com.stockflow.hq.domain.store.entity.StoreStock;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AllocationService {

    private final AllocationRepository allocationRepository;
    private final AllocationItemRepository allocationItemRepository;
    private final WarehouseRepository warehouseRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final ProductOptionRepository productOptionRepository;
    private final WarehouseStockRepository warehouseStockRepository;
    private final StoreStockRepository storeStockRepository;
    private final StockHistoryService stockHistoryService;
    private final StockWebSocketService stockWebSocketService;

    // 배분 요청
    @Transactional
    public AllocationResponseDto create(AllocationRequestDto request, String email) {
        Warehouse warehouse = warehouseRepository.findById(request.getWarehouseId())
                .orElseThrow(() -> new BusinessException(ErrorCode.WAREHOUSE_NOT_FOUND));
        Store store = storeRepository.findById(request.getStoreId())
                .orElseThrow(() -> new BusinessException(ErrorCode.STORE_NOT_FOUND));

        User requestedBy = userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        Allocation allocation = Allocation.builder()
                .warehouse(warehouse)
                .store(store)
                .status(AllocationStatus.REQUESTED)
                .requestedBy(requestedBy)
                .build();

        Allocation saved = allocationRepository.save(allocation);

        for (AllocationRequestDto.AllocationItemDto itemDto : request.getItems()) {
            ProductOption productOption = productOptionRepository.findById(itemDto.getProductOptionId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_OPTION_NOT_FOUND));

            AllocationItem item = AllocationItem.builder()
                    .allocation(saved)
                    .productOption(productOption)
                    .quantity(itemDto.getQuantity())
                    .build();

            allocationItemRepository.save(item);
        }

        // WebSocket: 배분 요청 알림 + 대시보드 갱신
        stockWebSocketService.sendAllocationUpdate(saved.getId(), AllocationStatus.REQUESTED.name());
        stockWebSocketService.sendDashboardUpdate();

        return AllocationResponseDto.from(saved, allocationItemRepository.findByAllocationId(saved.getId()));
    }

    // 배분 전체 조회
    public List<AllocationResponseDto> findAll() {
        return allocationRepository.findAll().stream()
                .map(allocation -> AllocationResponseDto.from(allocation,
                        allocationItemRepository.findByAllocationId(allocation.getId())))
                .collect(Collectors.toList());
    }

    // 배분 단건 조회
    public AllocationResponseDto findById(Long id) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ALLOCATION_NOT_FOUND));
        return AllocationResponseDto.from(allocation, allocationItemRepository.findByAllocationId(id));
    }

    // 배분 승인
    @Transactional
    public AllocationResponseDto approve(Long id, Long approvedById) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ALLOCATION_NOT_FOUND));

        if (allocation.getStatus() != AllocationStatus.REQUESTED) {
            throw new BusinessException(ErrorCode.ALLOCATION_INVALID_STATUS);
        }

        User approvedBy = userRepository.findById(approvedById)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        List<AllocationItem> items = allocationItemRepository.findByAllocationId(id);

        reserveStock(allocation, items);

        allocation.updateStatus(AllocationStatus.APPROVED, approvedBy);

        // WebSocket: 승인 알림 + 대시보드 갱신
        stockWebSocketService.sendAllocationUpdate(id, AllocationStatus.APPROVED.name());
        stockWebSocketService.sendDashboardUpdate();

        return AllocationResponseDto.from(allocation, items);
    }

    // 배분 출고 (창고 재고 차감)
    @Transactional
    public AllocationResponseDto ship(Long id) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ALLOCATION_NOT_FOUND));

        if (allocation.getStatus() != AllocationStatus.APPROVED) {
            throw new BusinessException(ErrorCode.ALLOCATION_INVALID_STATUS);
        }

        List<AllocationItem> items = allocationItemRepository.findByAllocationId(id);

        for (AllocationItem item : items) {
            WarehouseStock warehouseStock = findWarehouseStock(allocation, item);

            if (warehouseStock.getQuantity() < item.getQuantity()) {
                throw new BusinessException(ErrorCode.WAREHOUSE_STOCK_INSUFFICIENT);
            }

            // 실물재고 차감 + 예약 해제
            warehouseStock.confirmShipment(item.getQuantity());
            int updatedQty = warehouseStock.getQuantity();

            // WebSocket: 저재고 감지 시 알림
            if (updatedQty <= 10) {
                stockWebSocketService.sendLowStockAlert(
                        allocation.getWarehouse().getId(),
                        allocation.getWarehouse().getName(),
                        item.getProductOption().getSkuCode(),
                        updatedQty
                );
            }

            stockHistoryService.record(
                    null,
                    allocation.getWarehouse(),
                    item.getProductOption(),
                    StockHistoryType.OUT,
                    StockHistoryReason.ALLOCATION,
                    item.getQuantity(),
                    allocation.getApprovedBy()
            );
        }

        allocation.updateStatus(AllocationStatus.SHIPPED, allocation.getApprovedBy());

        // WebSocket: 출고 알림 + 대시보드 갱신
        stockWebSocketService.sendAllocationUpdate(id, AllocationStatus.SHIPPED.name());
        stockWebSocketService.sendDashboardUpdate();

        return AllocationResponseDto.from(allocation, items);
    }

    // 배분 입고완료 (매장 재고 추가)
    @Transactional
    public AllocationResponseDto receive(Long id) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ALLOCATION_NOT_FOUND));

        if (allocation.getStatus() != AllocationStatus.SHIPPED) {
            throw new BusinessException(ErrorCode.ALLOCATION_INVALID_STATUS);
        }

        List<AllocationItem> items = allocationItemRepository.findByAllocationId(id);

        for (AllocationItem item : items) {
            StoreStock storeStock = storeStockRepository
                    .findByStoreIdAndProductOptionId(
                            allocation.getStore().getId(),
                            item.getProductOption().getId())
                    .orElseGet(() -> StoreStock.builder()
                            .store(allocation.getStore())
                            .productOption(item.getProductOption())
                            .quantity(0)
                            .build());

            storeStock.updateQuantity(storeStock.getQuantity() + item.getQuantity());
            storeStockRepository.save(storeStock);

            stockHistoryService.record(
                    allocation.getStore(),
                    null,
                    item.getProductOption(),
                    StockHistoryType.IN,
                    StockHistoryReason.ALLOCATION,
                    item.getQuantity(),
                    allocation.getApprovedBy()
            );
        }

        allocation.updateStatus(AllocationStatus.RECEIVED, allocation.getApprovedBy());

        // WebSocket: 입고완료 알림 + 대시보드 갱신
        stockWebSocketService.sendAllocationUpdate(id, AllocationStatus.RECEIVED.name());
        stockWebSocketService.sendDashboardUpdate();

        return AllocationResponseDto.from(allocation, items);
    }

    // 배분 취소
    @Transactional
    public AllocationResponseDto cancel(Long id) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ALLOCATION_NOT_FOUND));

        if (allocation.isShipped()) {
            throw new BusinessException(ErrorCode.ALLOCATION_CANNOT_CANCEL);
        }
        if (allocation.getStatus() == AllocationStatus.CANCELLED) {
            throw new BusinessException(ErrorCode.ALLOCATION_ALREADY_CANCELLED);
        }

        if (allocation.getStatus() == AllocationStatus.APPROVED) {
            releaseReservedStock(allocation);
        }

        allocation.updateStatus(AllocationStatus.CANCELLED, allocation.getApprovedBy());

        // WebSocket: 취소 알림 + 대시보드 갱신
        stockWebSocketService.sendAllocationUpdate(id, AllocationStatus.CANCELLED.name());
        stockWebSocketService.sendDashboardUpdate();

        return AllocationResponseDto.from(allocation, allocationItemRepository.findByAllocationId(id));
    }

    // 승인: 실물재고는 그대로 두고 예약만 건다
    // 확인과 예약을 한 줄씩 함께 처리해야, 같은 상품이 두 줄이어도 초과 예약되지 않는다
    private void reserveStock(Allocation allocation, List<AllocationItem> items) {
        for (AllocationItem item : items) {
            WarehouseStock warehouseStock = findWarehouseStock(allocation, item);

            if (warehouseStock.getAvailableQuantity() < item.getQuantity()) {
                throw new BusinessException(ErrorCode.WAREHOUSE_STOCK_INSUFFICIENT);
            }
            warehouseStock.reserve(item.getQuantity());
        }
    }

    // 승인 취소: 걸어둔 예약을 푼다
    private void releaseReservedStock(Allocation allocation) {
        for (AllocationItem item : allocationItemRepository.findByAllocationId(allocation.getId())) {
            findWarehouseStock(allocation, item).releaseReservation(item.getQuantity());
        }
    }

    private WarehouseStock findWarehouseStock(Allocation allocation, AllocationItem item) {
        return warehouseStockRepository
                .findByWarehouseIdAndProductOptionId(
                        allocation.getWarehouse().getId(),
                        item.getProductOption().getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.WAREHOUSE_STOCK_NOT_FOUND));
    }
}