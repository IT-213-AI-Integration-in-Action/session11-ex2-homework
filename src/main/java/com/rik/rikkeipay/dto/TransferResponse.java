package com.rik.rikkeipay.dto;

public record TransferResponse(
        String transactionId,
        TransferStatus status,
        String message
) {

    public static TransferResponse success(String transactionId, String message) {
        return new TransferResponse(transactionId, TransferStatus.SUCCESS, message);
    }

    public static TransferResponse failed(String message) {
        return new TransferResponse(null, TransferStatus.FAILED, message);
    }

    public enum TransferStatus {
        SUCCESS,
        FAILED
    }
}