package com.stockflow.hq.domain.order;

import com.stockflow.hq.domain.order.entity.Order;
import com.stockflow.hq.domain.order.entity.OrderItem;
import com.stockflow.hq.domain.order.entity.OrderStatus;
import com.stockflow.hq.domain.order.repository.OrderItemRepository;
import com.stockflow.hq.domain.order.repository.OrderRepository;
import com.stockflow.hq.domain.order.service.OrderService;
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
import com.stockflow.hq.domain.warehouse.repository.WarehouseStockRepository;
import com.stockflow.hq.global.exception.BusinessException;
import com.stockflow.hq.global.websocket.StockWebSocketService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock StoreRepository storeRepository;
    @Mock UserRepository userRepository;
    @Mock ProductOptionRepository productOptionRepository;
    @Mock WarehouseStockRepository warehouseStockRepository;
    @Mock StoreStockRepository storeStockRepository;
    @Mock StockHistoryService stockHistoryService;
    @Mock StockWebSocketService stockWebSocketService;
    @InjectMocks OrderService orderService;

    @Test
    void 같은_상품_두_줄의_합이_가용재고를_넘으면_승인_실패() {
        Warehouse warehouse = Warehouse.builder().id(1L).build();
        Store store = Store.builder().id(1L).warehouse(warehouse).build();
        ProductOption option = ProductOption.builder().id(1L).build();
        Order order = Order.builder().id(10L).store(store).status(OrderStatus.REQUESTED).build();
        OrderItem item = OrderItem.builder().order(order).productOption(option).quantity(60).build();
        WarehouseStock stock = WarehouseStock.builder().warehouse(warehouse).productOption(option).quantity(100).build();

        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).build()));
        when(orderItemRepository.findByOrderId(10L)).thenReturn(List.of(item, item));
        when(warehouseStockRepository.findByWarehouseIdAndProductOptionId(1L, 1L)).thenReturn(Optional.of(stock));

        assertThatThrownBy(() -> orderService.approve(10L, 1L)).isInstanceOf(BusinessException.class);
    }
}
