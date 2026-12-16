package com.stockflow.hq.domain.allocation.entity;

import com.stockflow.hq.domain.store.entity.Store;
import com.stockflow.hq.domain.user.entity.User;
import com.stockflow.hq.domain.warehouse.entity.Warehouse;
import com.stockflow.hq.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@Table(name = "allocations")
public class Allocation extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @ColumnDefault("0")
    @Column(nullable = false)
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @Enumerated(EnumType.STRING)
    private AllocationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by")
    private User requestedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    // 창고에서 이미 나간 배분인지 (출고 또는 입고완료)
    public boolean isShipped() {
        return status == AllocationStatus.SHIPPED || status == AllocationStatus.RECEIVED;
    }

    public void updateStatus(AllocationStatus status, User approvedBy) {
        this.status = status;
        this.approvedBy = approvedBy;
    }
}