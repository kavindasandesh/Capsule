package com.capsule.jobs;

import com.capsule.domain.StoredFile;
import com.capsule.repository.StoredFileRepository;
import com.capsule.storage.FileStorageService;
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
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrphanFileCleanupJob {

    private final StoredFileRepository storedFileRepository;
    private final FileStorageService fileStorageService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Value("${capsule.jobs.enabled:true}")
    private boolean jobsEnabled;

    @Value("${capsule.storage.orphan-retention-days:7}")
    private int orphanRetentionDays;

    private static final int BATCH_SIZE = 200;

    @Scheduled(cron = "${capsule.jobs.orphan-files.cron:0 0 3 * * *}", zone = "${capsule.timezone:Asia/Colombo}")
    public void run() {
        if (!jobsEnabled) {
            return;
        }
        processOrphanFiles(Instant.now(clock));
    }

    public int processOrphanFiles(Instant now) {
        Instant cutoff = now.minus(orphanRetentionDays, ChronoUnit.DAYS);
        int totalProcessed = 0;
        int pageNumber = 0;

        while (true) {
            Page<StoredFile> page = storedFileRepository.findOrphanFiles(cutoff, PageRequest.of(pageNumber, BATCH_SIZE));
            if (page.isEmpty()) {
                break;
            }

            List<StoredFile> batch = page.getContent();
            List<String> keysToDelete = new ArrayList<>();
            boolean hasMore = (page.getNumberOfElements() == BATCH_SIZE);

            try {
                int batchProcessed = transactionTemplate.execute(status -> {
                    for (StoredFile file : batch) {
                        keysToDelete.add(file.getStorageKey());
                    }
                    storedFileRepository.deleteAll(batch);
                    return batch.size();
                });

                // Delete physical files after DB transaction commit
                for (String key : keysToDelete) {
                    try {
                        fileStorageService.delete(key);
                    } catch (Exception e) {
                        log.warn("Tolerated error deleting physical file for key {}: {}", key, e.getMessage());
                    }
                }

                totalProcessed += batchProcessed;
            } catch (Exception e) {
                log.error("Error processing batch of orphan files: {}", e.getMessage());
                pageNumber++;
            }

            if (!hasMore) {
                break;
            }
        }

        log.info("OrphanFileCleanupJob completed: deleted {} files at {}", totalProcessed, now);
        return totalProcessed;
    }
}
