package com.stockflow.hq.domain.stockhistory.entity;

import com.stockflow.hq.domain.product.entity.ProductOption;
import com.stockflow.hq.domain.store.entity.Store;
import com.stockflow.hq.domain.user.entity.User;
import com.stockflow.hq.domain.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@Table(name = "stock_histories")
public class StockHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_option_id")
    private ProductOption productOption;

    @Enumerated(EnumType.STRING)
    private StockHistoryType type;

    @Enumerated(EnumType.STRING)
    private StockHistoryReason reason;

    @Column(name = "reason_detail", length = 200)
    private String reasonDetail;

    private int quantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}