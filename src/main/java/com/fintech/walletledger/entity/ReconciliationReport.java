package com.fintech.walletledger.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "reconciliation_reports", indexes = {
        @Index(name = "idx_reconcile_date", columnList = "reconcile_date")
})
public class ReconciliationReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reconcile_date", nullable = false)
    private LocalDate reconcileDate;

    @Column(name = "total_matched", nullable = false)
    private int totalMatched;

    @Column(name = "total_mismatched", nullable = false)
    private int totalMismatched;

    @Column(name = "details_json", columnDefinition = "TEXT", nullable = false)
    private String detailsJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ReconciliationReport() {
    }

    public ReconciliationReport(LocalDate reconcileDate, int totalMatched, int totalMismatched, String detailsJson) {
        this.reconcileDate = reconcileDate;
        this.totalMatched = totalMatched;
        this.totalMismatched = totalMismatched;
        this.detailsJson = detailsJson;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getReconcileDate() {
        return reconcileDate;
    }

    public void setReconcileDate(LocalDate reconcileDate) {
        this.reconcileDate = reconcileDate;
    }

    public int getTotalMatched() {
        return totalMatched;
    }

    public void setTotalMatched(int totalMatched) {
        this.totalMatched = totalMatched;
    }

    public int getTotalMismatched() {
        return totalMismatched;
    }

    public void setTotalMismatched(int totalMismatched) {
        this.totalMismatched = totalMismatched;
    }

    public String getDetailsJson() {
        return detailsJson;
    }

    public void setDetailsJson(String detailsJson) {
        this.detailsJson = detailsJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
