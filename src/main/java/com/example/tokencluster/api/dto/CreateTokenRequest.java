package com.example.tokencluster.api.dto;

import java.math.BigDecimal;
import java.util.List;

/** Totals are calculated on the server; the client only sends items, quantities and prices. */
public record CreateTokenRequest(String customerName, String createdBy, List<Line> lines) {

    public record Line(String itemName, int qty, BigDecimal unitPrice) {
    }
}
