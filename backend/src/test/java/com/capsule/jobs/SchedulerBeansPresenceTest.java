package com.capsule.jobs;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
@TestPropertySource(properties = "capsule.jobs.enabled=true")
class SchedulerBeansPresenceTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("Scheduler beans are present when jobs.enabled is true")
    void testSchedulerBeansPresentWhenJobsEnabledIsTrue() {
        assertThat(applicationContext.containsBean("listingExpiryJob")).isTrue();
        assertThat(applicationContext.containsBean("staleClaimRequestJob")).isTrue();
        assertThat(applicationContext.containsBean("orphanFileCleanupJob")).isTrue();
        assertThat(applicationContext.containsBean("refreshTokenCleanupJob")).isTrue();

        ListingExpiryJob listingExpiryJob = applicationContext.getBean(ListingExpiryJob.class);
        assertThat(listingExpiryJob).isNotNull();

        StaleClaimRequestJob staleClaimRequestJob = applicationContext.getBean(StaleClaimRequestJob.class);
        assertThat(staleClaimRequestJob).isNotNull();

        OrphanFileCleanupJob orphanFileCleanupJob = applicationContext.getBean(OrphanFileCleanupJob.class);
        assertThat(orphanFileCleanupJob).isNotNull();

        RefreshTokenCleanupJob refreshTokenCleanupJob = applicationContext.getBean(RefreshTokenCleanupJob.class);
        assertThat(refreshTokenCleanupJob).isNotNull();
    }
}
