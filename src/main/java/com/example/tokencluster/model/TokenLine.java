package com.example.tokencluster.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TokenLine implements Serializable {

    private static final long serialVersionUID = 1L;

    private String itemName;
    private int qty;
    private BigDecimal unitPrice;
    private BigDecimal lineTotal;
}
