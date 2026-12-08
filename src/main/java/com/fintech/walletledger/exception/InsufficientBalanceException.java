package com.fintech.walletledger.exception;

import org.springframework.http.HttpStatus;

public class InsufficientBalanceException extends FintechException {

    public InsufficientBalanceException(String message) {
        super("INSUFFICIENT_BALANCE", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
