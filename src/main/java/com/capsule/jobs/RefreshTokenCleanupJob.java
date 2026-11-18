package com.capsule.jobs;

import com.capsule.domain.RefreshToken;
import com.capsule.repository.RefreshTokenRepository;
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
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupJob {

    private final RefreshTokenRepository refreshTokenRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Value("${capsule.jobs.enabled:true}")
    private boolean jobsEnabled;

    @Value("${capsule.security.jwt.refresh-token-cleanup-days:30}")
    private int retentionDays;

    private static final int BATCH_SIZE = 200;

    @Scheduled(cron = "${capsule.jobs.refresh-tokens.cron:0 0 4 * * *}", zone = "${capsule.timezone:Asia/Colombo}")
    public void run() {
        if (!jobsEnabled) {
            return;
        }
        processExpiredRefreshTokens(Instant.now(clock));
    }

    public int processExpiredRefreshTokens(Instant now) {
        Instant cutoff = now.minus(retentionDays, ChronoUnit.DAYS);
        int totalProcessed = 0;
        int pageNumber = 0;

        while (true) {
            Page<RefreshToken> page = refreshTokenRepository.findExpiredTokens(cutoff, PageRequest.of(pageNumber, BATCH_SIZE));
            if (page.isEmpty()) {
                break;
            }

            List<RefreshToken> batch = page.getContent();
            List<UUID> ids = batch.stream().map(RefreshToken::getId).toList();
            boolean hasMore = (page.getNumberOfElements() == BATCH_SIZE);

            try {
                int batchProcessed = transactionTemplate.execute(status -> {
                    refreshTokenRepository.nullifyReplacedByForIds(ids);
                    return refreshTokenRepository.deleteByIds(ids);
                });
                totalProcessed += batchProcessed;
            } catch (Exception e) {
                log.error("Error processing batch of expired refresh tokens: {}", e.getMessage());
                pageNumber++;
            }

            if (!hasMore) {
                break;
            }
        }

        log.info("RefreshTokenCleanupJob completed: deleted {} tokens at {}", totalProcessed, now);
        return totalProcessed;
    }
}
