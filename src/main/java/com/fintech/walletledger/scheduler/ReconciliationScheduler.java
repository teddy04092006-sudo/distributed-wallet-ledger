package com.fintech.walletledger.scheduler;

import com.fintech.walletledger.dto.ReconciliationReportResponse;
import com.fintech.walletledger.service.ReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationScheduler.class);

    private final ReconciliationService reconciliationService;
    private final boolean schedulerEnabled;

    public ReconciliationScheduler(ReconciliationService reconciliationService,
                                   @Value("${app.reconciliation.scheduler-enabled:true}") boolean schedulerEnabled) {
        this.reconciliationService = reconciliationService;
        this.schedulerEnabled = schedulerEnabled;
    }

    @Scheduled(cron = "${app.reconciliation.cron:0 0 2 * * *}")
    public void runScheduledReconciliation() {
        if (!schedulerEnabled) {
            return;
        }
        log.info("Starting scheduled daily bank reconciliation job...");
        ReconciliationReportResponse report = reconciliationService.runReconciliation();
        log.info("Scheduled reconciliation finished: reportId={}, matched={}, mismatched={}",
                report.id(), report.totalMatched(), report.totalMismatched());
    }
}
