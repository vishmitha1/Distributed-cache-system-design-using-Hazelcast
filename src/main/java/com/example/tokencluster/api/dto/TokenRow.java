package com.example.tokencluster.api.dto;

import com.example.tokencluster.model.Token;

/** A token plus where it lives in the cluster right now. */
public record TokenRow(Token token, int partitionId, String ownerAddress, String ownerNode) {
}
