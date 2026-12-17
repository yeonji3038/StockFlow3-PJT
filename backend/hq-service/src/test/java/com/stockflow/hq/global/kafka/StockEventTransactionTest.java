package com.stockflow.hq.global.kafka;

import com.stockflow.common.kafka.dto.StockChangeEvent;
import com.stockflow.hq.domain.product.entity.Product;
import com.stockflow.hq.domain.product.entity.ProductOption;
import com.stockflow.hq.domain.product.repository.ProductOptionRepository;
import com.stockflow.hq.domain.size.entity.Size;
import com.stockflow.hq.domain.stockhistory.service.StockHistoryService;
import com.stockflow.hq.domain.store.dto.StoreStockRequestDto;
import com.stockflow.hq.domain.store.entity.Store;
import com.stockflow.hq.domain.store.entity.StoreStock;
import com.stockflow.hq.domain.store.repository.StoreRepository;
import com.stockflow.hq.domain.store.repository.StoreStockRepository;
import com.stockflow.hq.domain.store.service.StoreStockService;
import com.stockflow.hq.domain.user.entity.User;
import com.stockflow.hq.domain.user.repository.UserRepository;
import com.stockflow.hq.global.kafka.producer.StockEventProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// 실제 서비스로 재고를 수정하고, 커밋과 롤백에 따라 Kafka 전송이 달라지는지 확인한다
@DataJpaTest
@Import({StoreStockService.class, StockEventProducer.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class StockEventTransactionTest {

    @Autowired StoreStockService storeStockService;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean StoreStockRepository storeStockRepository;
    @MockitoBean StoreRepository storeRepository;
    @MockitoBean ProductOptionRepository productOptionRepository;
    @MockitoBean UserRepository userRepository;
    @MockitoBean StockHistoryService stockHistoryService;
    @MockitoBean KafkaTemplate<String, StockChangeEvent> kafkaTemplate;

    @BeforeEach
    void setUp() {
        Store store = Store.builder().id(1L).name("매장").build();
        ProductOption option = ProductOption.builder().id(1L).skuCode("SKU")
                .product(Product.builder().id(1L).name("상품").build())
                .size(Size.builder().id(1L).name("M").build())
                .build();
        StoreStock stock = StoreStock.builder().id(5L).store(store).productOption(option).quantity(10).build();
        when(storeStockRepository.findById(5L)).thenReturn(Optional.of(stock));
        when(userRepository.findByEmail("a@b.c")).thenReturn(Optional.of(User.builder().id(1L).build()));
        when(kafkaTemplate.send(any(), any(), any())).thenReturn(new CompletableFuture<>());
    }

    private void updateStock() {
        StoreStockRequestDto request = new StoreStockRequestDto();
        ReflectionTestUtils.setField(request, "quantity", 7);
        ReflectionTestUtils.setField(request, "reason", "판매");
        storeStockService.update(5L, request, "a@b.c");
    }

    @Test
    void 롤백되면_이벤트를_보내지_않는다() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            updateStock();
            status.setRollbackOnly();
        });

        verify(kafkaTemplate, never()).send(any(), any(), any());
    }

    @Test
    void 커밋되면_이벤트를_보낸다() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> updateStock());

        verify(kafkaTemplate).send(any(), any(), any());
    }
}