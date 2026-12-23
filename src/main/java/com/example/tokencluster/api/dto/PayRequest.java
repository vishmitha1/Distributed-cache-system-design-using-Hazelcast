package com.example.tokencluster.api.dto;

import java.math.BigDecimal;

/** Both optional: a missing invoiceNo is generated, a missing paidTotal defaults to the bill total. */
public record PayRequest(String invoiceNo, BigDecimal paidTotal) {
}
