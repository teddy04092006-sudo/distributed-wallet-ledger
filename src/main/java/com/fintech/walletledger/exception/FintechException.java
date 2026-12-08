package com.fintech.walletledger.exception;

import org.springframework.http.HttpStatus;

public class FintechException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus status;

    public FintechException(String errorCode, String message, HttpStatus status) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
