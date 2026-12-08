package com.fintech.walletledger.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends FintechException {

    public ResourceNotFoundException(String message) {
        super("RESOURCE_NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }
}
