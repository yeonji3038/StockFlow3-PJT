package com.stockflow.hq.domain.store.service;

import com.stockflow.hq.domain.stockhistory.entity.StockHistoryReason;

record StockEditReason(StockHistoryReason reason, String detail) {

    static StockEditReason from(String input) {
        if (input == null || input.isBlank()) {
            return new StockEditReason(StockHistoryReason.SALE, null);
        }
        String text = input.trim();
        return StockHistoryReason.find(text)
                .map(reason -> new StockEditReason(reason, null))
                .orElseGet(() -> new StockEditReason(StockHistoryReason.ETC, text));
    }
}