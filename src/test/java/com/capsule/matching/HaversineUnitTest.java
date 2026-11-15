package com.capsule.matching;

import com.capsule.service.MatchingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class HaversineUnitTest {

    @Test
    @DisplayName("Colombo to Kandy distance is ~94 km with 2 km tolerance")
    void testColomboToKandyDistance() {
        // Colombo coordinates: 6.9271, 79.8612
        // Kandy coordinates: 7.2906, 80.6337
        Double colomboLat = 6.9271;
        Double colomboLon = 79.8612;
        Double kandyLat = 7.2906;
        Double kandyLon = 80.6337;

        Double distance = MatchingService.calculateHaversineDistanceKm(colomboLat, colomboLon, kandyLat, kandyLon);

        assertThat(distance).isNotNull();
        assertThat(distance).isCloseTo(94.0, offset(2.0));
    }

    @Test
    @DisplayName("Missing coordinates return null")
    void testMissingCoordinatesReturnNull() {
        assertThat(MatchingService.calculateHaversineDistanceKm(null, 79.8612, 7.2906, 80.6337)).isNull();
        assertThat(MatchingService.calculateHaversineDistanceKm(6.9271, null, 7.2906, 80.6337)).isNull();
        assertThat(MatchingService.calculateHaversineDistanceKm(6.9271, 79.8612, null, 80.6337)).isNull();
        assertThat(MatchingService.calculateHaversineDistanceKm(6.9271, 79.8612, 7.2906, null)).isNull();
    }

    @Test
    @DisplayName("Same point returns 0.0 km")
    void testSamePointReturnsZero() {
        Double distance = MatchingService.calculateHaversineDistanceKm(6.9271, 79.8612, 6.9271, 79.8612);
        assertThat(distance).isEqualTo(0.0);
    }
}
