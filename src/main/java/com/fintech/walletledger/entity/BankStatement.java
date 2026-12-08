package com.fintech.walletledger.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "bank_statements", indexes = {
        @Index(name = "idx_bank_ref_code", columnList = "bank_ref_code", unique = true),
        @Index(name = "idx_bank_account_number", columnList = "account_number")
})
public class BankStatement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bank_ref_code", nullable = false, unique = true, length = 64)
    private String bankRefCode;

    @Column(name = "account_number", nullable = false, length = 32)
    private String accountNumber;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "transaction_time", nullable = false)
    private LocalDateTime transactionTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private BankStatementStatus status = BankStatementStatus.SETTLED;

    public BankStatement() {
    }

    public BankStatement(String bankRefCode, String accountNumber, BigDecimal amount,
                         LocalDateTime transactionTime, BankStatementStatus status) {
        this.bankRefCode = bankRefCode;
        this.accountNumber = accountNumber;
        this.amount = amount;
        this.transactionTime = transactionTime;
        this.status = status != null ? status : BankStatementStatus.SETTLED;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBankRefCode() {
        return bankRefCode;
    }

    public void setBankRefCode(String bankRefCode) {
        this.bankRefCode = bankRefCode;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getTransactionTime() {
        return transactionTime;
    }

    public void setTransactionTime(LocalDateTime transactionTime) {
        this.transactionTime = transactionTime;
    }

    public BankStatementStatus getStatus() {
        return status;
    }

    public void setStatus(BankStatementStatus status) {
        this.status = status;
    }
}
