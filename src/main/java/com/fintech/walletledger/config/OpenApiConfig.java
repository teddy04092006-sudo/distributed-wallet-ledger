package com.fintech.walletledger.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI walletLedgerOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Distributed Wallet & Payment Ledger API")
                        .version("1.0.0")
                        .description("Double-Entry Fintech Wallet, Redis Idempotency Guard, Deadlock-Free P2P Transfers, and Automated Bank Reconciliation Engine.")
                        .contact(new Contact()
                                .name("Fintech Architecture Team")
                                .email("architecture@fintech-ledger.local")));
    }
}
