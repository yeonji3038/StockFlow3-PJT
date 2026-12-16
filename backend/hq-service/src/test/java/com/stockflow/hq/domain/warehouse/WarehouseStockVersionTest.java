package com.stockflow.hq.domain.warehouse;

import com.stockflow.hq.domain.warehouse.entity.WarehouseStock;
import com.stockflow.hq.domain.warehouse.repository.WarehouseStockRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 테스트 트랜잭션을 끄고, 저장할 때마다 따로 커밋해서 동시 수정을 흉내낸다
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class WarehouseStockVersionTest {

    @Autowired WarehouseStockRepository repository;

    @Test
    void 먼저_읽은_값으로_나중에_저장하면_실패() {
        Long id = repository.save(WarehouseStock.builder().quantity(100).build()).getId();
        WarehouseStock first = repository.findById(id).orElseThrow();
        WarehouseStock second = repository.findById(id).orElseThrow();

        first.reserve(80);
        repository.save(first);
        second.reserve(50);

        assertThatThrownBy(() -> repository.save(second))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(repository.findById(id).orElseThrow().getReservedQuantity()).isEqualTo(80);
    }
}
