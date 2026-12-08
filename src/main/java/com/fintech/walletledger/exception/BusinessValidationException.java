package com.fintech.walletledger.exception;

import org.springframework.http.HttpStatus;

public class BusinessValidationException extends FintechException {

    public BusinessValidationException(String errorCode, String message) {
        super(errorCode, message, HttpStatus.BAD_REQUEST);
    }

    public BusinessValidationException(String errorCode, String message, HttpStatus status) {
        super(errorCode, message, status);
    }
}
