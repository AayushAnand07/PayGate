package org.gateway.paygate.operations.settlement;


import io.lettuce.core.internal.Futures;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gateway.paygate.merchant.api.MerchantLookupService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Component
@Slf4j
@RequiredArgsConstructor
public class SettlementEngine {

    private final MerchantLookupService merchantLookupService;
    private final SettlementTransactionExecutor settlementTransactionExecutor;

    @Scheduled(cron = "0 0 0 * * ?") // Runs every day at midnight
    public void runScheduledSettlement() {
        log.info("Running scheduled settlement process...");
        run();
    }

    public void run(){
        List<UUID> merchantIds = merchantLookupService.ListActiveMerchantIds();
        log.info("Running settlement for merchants: {}", merchantIds.size());
        try (ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor()){
        List<Future<?>> futures = new ArrayList<>();
        for(UUID merchantId : merchantIds){ // this for loop has spawned multiple virtual threads for single scheduler thread
            futures.add(executorService.submit(() -> {
                // this calls the settlement executor based on what executor is defined if a thread pool then on that or if virtual thread then on that
                try {
                    log.info("Running settlement for merchant: {}", merchantId);
                    settlementTransactionExecutor.processForMerchant(merchantId, LocalDateTime.now());
                } catch (Exception e) {
                    log.error("Error running settlement for merchant: {}", merchantId, e);
                }
            }));
        }
        for(Future<?> f : futures){
                try {
                    f.get(); // this will tell which all settlement succedded so will wait for future
                } catch (Exception e) {
                    log.error("Error waiting for settlement tasks to complete", e);
                    throw new RuntimeException(e);
                }
            }
        } catch (Exception e) {
            log.error("Error running settlement process", e);
        }

        log.info("Settlement Batch completed.");

    }

}
