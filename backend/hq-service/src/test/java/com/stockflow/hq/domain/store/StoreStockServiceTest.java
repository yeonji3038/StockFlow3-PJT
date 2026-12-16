package com.stockflow.hq.domain.store;

import com.stockflow.hq.domain.product.entity.Product;
import com.stockflow.hq.domain.product.entity.ProductOption;
import com.stockflow.hq.domain.product.repository.ProductOptionRepository;
import com.stockflow.hq.domain.size.entity.Size;
import com.stockflow.hq.domain.stockhistory.entity.StockHistoryReason;
import com.stockflow.hq.domain.stockhistory.entity.StockHistoryType;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoreStockServiceTest {

    @Mock StoreStockRepository storeStockRepository;
    @Mock StoreRepository storeRepository;
    @Mock ProductOptionRepository productOptionRepository;
    @Mock StockHistoryService stockHistoryService;
    @Mock UserRepository userRepository;
    @Mock StockEventProducer stockEventProducer;
    @InjectMocks StoreStockService storeStockService;

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "null,          SALE,   null",
            "'  ',          SALE,   null",
            "판매,          SALE,   null",
            "LOST,          LOST,   null",
            "기타,          ETC,    null",
            "행사 증정,     ETC,    행사 증정"
    })
    void 사유_저장(String input, StockHistoryReason reason, String detail) {
        Store store = Store.builder().id(1L).name("매장").build();
        ProductOption option = ProductOption.builder().id(1L).skuCode("SKU")
                .product(Product.builder().id(1L).name("상품").build())
                .size(Size.builder().id(1L).name("M").build())
                .build();
        StoreStock stock = StoreStock.builder().id(5L).store(store).productOption(option).quantity(10).build();
        User user = User.builder().id(1L).build();
        when(storeStockRepository.findById(5L)).thenReturn(Optional.of(stock));
        when(userRepository.findByEmail("a@b.c")).thenReturn(Optional.of(user));

        StoreStockRequestDto request = new StoreStockRequestDto();
        ReflectionTestUtils.setField(request, "quantity", 7);
        ReflectionTestUtils.setField(request, "reason", input);

        storeStockService.update(5L, request, "a@b.c");

        verify(stockHistoryService).record(store, null, option, StockHistoryType.OUT, reason, detail, 3, user);
    }
}
