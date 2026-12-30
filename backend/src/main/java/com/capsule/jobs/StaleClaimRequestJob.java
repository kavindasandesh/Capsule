package com.capsule.jobs;

import com.capsule.domain.Claim;
import com.capsule.repository.ClaimRepository;
import com.capsule.service.ClaimService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class StaleClaimRequestJob {

    private final ClaimRepository claimRepository;
    private final ClaimService claimService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Value("${capsule.jobs.enabled:true}")
    private boolean jobsEnabled;

    @Value("${capsule.claims.request-timeout-days:7}")
    private int timeoutDays;

    private static final int BATCH_SIZE = 200;

    @Scheduled(cron = "${capsule.jobs.stale-claims.cron:0 0 2 * * *}", zone = "${capsule.timezone:Asia/Colombo}")
    public void run() {
        if (!jobsEnabled) {
            return;
        }
        processStaleClaims(Instant.now(clock));
    }

    public int processStaleClaims(Instant now) {
        Instant cutoff = now.minus(timeoutDays, ChronoUnit.DAYS);
        int totalProcessed = 0;
        int pageNumber = 0;

        while (true) {
            Page<Claim> page = claimRepository.findStaleRequestedClaims(cutoff, PageRequest.of(pageNumber, BATCH_SIZE));
            if (page.isEmpty()) {
                break;
            }

            List<Claim> batch = page.getContent();
            boolean hasMore = (page.getNumberOfElements() == BATCH_SIZE);
            try {
                int batchProcessed = transactionTemplate.execute(status -> {
                    int count = 0;
                    for (Claim claim : batch) {
                        try {
                            claimService.cancelClaim(claim.getId(), null, "SYSTEM: request timed out");
                            count++;
                        } catch (Exception e) {
                            log.error("Failed to cancel stale claim id {}: {}", claim.getId(), e.getMessage());
                        }
                    }
                    return count;
                });
                totalProcessed += batchProcessed;
                if (batchProcessed == 0) {
                    pageNumber++;
                }
            } catch (Exception e) {
                log.error("Error processing batch of stale claims: {}", e.getMessage());
                pageNumber++;
            }

            if (!hasMore) {
                break;
            }
        }

        log.info("StaleClaimRequestJob completed: processed {} items at {}", totalProcessed, now);
        return totalProcessed;
    }
}
