package com.challenge.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CampaignMetrics")
class CampaignMetricsTest {

    @Test
    @DisplayName("should accumulate values across multiple rows")
    void testAccumulation() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");

        metrics.accumulate(12000, 300, 45.50, 12);
        metrics.accumulate(14000, 340, 48.20, 15);

        assertEquals("CMP001", metrics.getCampaignId());
        assertEquals(26000, metrics.getTotalImpressions());
        assertEquals(640, metrics.getTotalClicks());
        assertEquals(93.70, metrics.getTotalSpend(), 0.01);
        assertEquals(27, metrics.getTotalConversions());
    }

    @Test
    @DisplayName("should compute CTR correctly")
    void testCtrCalculation() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");
        metrics.accumulate(10000, 500, 100.0, 10);

        assertEquals(0.05, metrics.getCtr(), 1e-9);
    }

    @Test
    @DisplayName("should return 0.0 CTR when impressions are zero")
    void testCtrWithZeroImpressions() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");

        assertEquals(0.0, metrics.getCtr());
    }

    @Test
    @DisplayName("should compute CPA correctly")
    void testCpaCalculation() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");
        metrics.accumulate(10000, 500, 200.0, 10);

        assertEquals(20.0, metrics.getCpa(), 1e-9);
    }

    @Test
    @DisplayName("should return NaN for CPA when conversions are zero")
    void testCpaWithZeroConversions() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");
        metrics.accumulate(10000, 500, 200.0, 0);

        assertTrue(Double.isNaN(metrics.getCpa()));
        assertFalse(metrics.hasConversions());
    }

    @Test
    @DisplayName("should report hasConversions correctly")
    void testHasConversions() {
        CampaignMetrics withConversions = new CampaignMetrics("CMP001");
        withConversions.accumulate(1000, 50, 10.0, 5);
        assertTrue(withConversions.hasConversions());

        CampaignMetrics withoutConversions = new CampaignMetrics("CMP002");
        withoutConversions.accumulate(1000, 50, 10.0, 0);
        assertFalse(withoutConversions.hasConversions());
    }

    @Test
    @DisplayName("should handle large values without overflow")
    void testLargeValues() {
        CampaignMetrics metrics = new CampaignMetrics("CMP001");

        // Simulate many accumulations with large values
        for (int i = 0; i < 1000; i++) {
            metrics.accumulate(1_000_000, 50_000, 10_000.0, 500);
        }

        assertEquals(1_000_000_000L, metrics.getTotalImpressions());
        assertEquals(50_000_000L, metrics.getTotalClicks());
        assertEquals(10_000_000.0, metrics.getTotalSpend(), 0.01);
        assertEquals(500_000L, metrics.getTotalConversions());
        assertEquals(0.05, metrics.getCtr(), 1e-9);
        assertEquals(20.0, metrics.getCpa(), 1e-9);
    }

    @Test
    @DisplayName("should produce readable toString output")
    void testToString() {
        CampaignMetrics metrics = new CampaignMetrics("CMP042");
        metrics.accumulate(125000, 6250, 12500.50, 625);

        String result = metrics.toString();
        assertTrue(result.contains("CMP042"));
        assertTrue(result.contains("125000"));
    }
}
