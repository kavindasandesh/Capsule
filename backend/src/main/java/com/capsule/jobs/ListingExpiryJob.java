package com.capsule.jobs;

import com.capsule.domain.Claim;
import com.capsule.domain.ClaimStatus;
import com.capsule.domain.Listing;
import com.capsule.domain.ListingStatus;
import com.capsule.repository.ClaimRepository;
import com.capsule.repository.ListingRepository;
import com.capsule.service.NotificationService;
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
import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ListingExpiryJob {

    private final ListingRepository listingRepository;
    private final ClaimRepository claimRepository;
    private final NotificationService notificationService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Value("${capsule.jobs.enabled:true}")
    private boolean jobsEnabled;

    private static final int BATCH_SIZE = 200;

    @Scheduled(cron = "${capsule.jobs.listing-expiry.cron:0 0 1 * * *}", zone = "${capsule.timezone:Asia/Colombo}")
    public void run() {
        if (!jobsEnabled) {
            return;
        }
        processListingExpiries(Instant.now(clock));
    }

    public int processListingExpiries(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());
        int totalProcessed = 0;
        int pageNumber = 0;

        while (true) {
            final int[] batchProcessed = {0};
            final int[] transitionedOutOfQuery = {0};
            final boolean[] hasMore = {false};
            try {
                final int currentPage = pageNumber;
                transactionTemplate.executeWithoutResult(status -> {
                    Page<Listing> page = listingRepository.findExpiredPendingOrApprovedListings(today, PageRequest.of(currentPage, BATCH_SIZE));
                    if (page.isEmpty()) {
                        return;
                    }
                    hasMore[0] = (page.getNumberOfElements() == BATCH_SIZE);

                    for (Listing listing : page.getContent()) {
                        if (listing.getQuantityReserved() == 0) {
                            listing.setStatus(ListingStatus.EXPIRED);
                            listingRepository.save(listing);

                            notificationService.create(
                                    listing.getDonor().getId(),
                                    "LISTING_EXPIRED",
                                    "Listing Expired",
                                    "Your listing for " + listing.getCatalog().getDisplayName() + " has expired.",
                                    listing.getId()
                            );
                            batchProcessed[0]++;
                            transitionedOutOfQuery[0]++;
                        } else {
                            // quantity_reserved > 0: keep listing, move active claims to ISSUE_REPORTED
                            List<Claim> activeClaims = claimRepository.findActiveReservedClaimsByListingId(listing.getId());
                            for (Claim claim : activeClaims) {
                                claim.setStatus(ClaimStatus.ISSUE_REPORTED);
                                claim.setIssueReason("SYSTEM: listing expired");
                                claim.setIssueReportedBy(null);
                                claim.setIssueReportedAt(now);
                                claimRepository.save(claim);

                                // Notify patient
                                notificationService.create(
                                        claim.getPatient().getId(),
                                        "CLAIM_ISSUE_REPORTED",
                                        "Listing Expired - Issue Reported",
                                        "An issue was reported on your claim for " + listing.getCatalog().getDisplayName() + ": SYSTEM: listing expired.",
                                        claim.getId()
                                );

                                // Notify donor (alias only)
                                notificationService.create(
                                        listing.getDonor().getId(),
                                        "CLAIM_ISSUE_REPORTED",
                                        "Listing Expired - Issue Reported",
                                        "An issue was reported on claim for " + listing.getCatalog().getDisplayName() +
                                                " by patient " + claim.getPatient().getPublicAlias() + ": SYSTEM: listing expired.",
                                        claim.getId()
                                );
                                batchProcessed[0]++;
                            }
                        }
                    }
                });

                totalProcessed += batchProcessed[0];

                if (!hasMore[0]) {
                    break;
                }
                if (transitionedOutOfQuery[0] == 0) {
                    pageNumber++;
                }
            } catch (Exception e) {
                log.error("Error processing batch of expired listings: {}", e.getMessage(), e);
                pageNumber++;
                if (!hasMore[0]) {
                    break;
                }
            }
        }

        log.info("ListingExpiryJob completed: processed {} items at {}", totalProcessed, now);
        return totalProcessed;
    }
}
