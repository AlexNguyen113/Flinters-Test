package com.challenge;

import com.challenge.model.CampaignMetrics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AdDataAggregator - Ranking Logic")
class AdDataAggregatorTest {

    @Test
    @DisplayName("should return top N campaigns by highest CTR")
    void testTopByCtr() {
        Map<String, CampaignMetrics> metricsMap = createTestMetrics();

        List<CampaignMetrics> top3 = AdDataAggregator.getTopByCtr(metricsMap, 3);

        assertEquals(3, top3.size());
        // CMP003 has CTR = 500/5000 = 0.10
        assertEquals("CMP003", top3.get(0).getCampaignId());
        // CMP001 has CTR = 640/26000 ≈ 0.0246
        assertEquals("CMP001", top3.get(1).getCampaignId());
        // CMP002 has CTR = 120/8000 = 0.015
        assertEquals("CMP002", top3.get(2).getCampaignId());
    }

    @Test
    @DisplayName("should return top N campaigns by lowest CPA")
    void testTopByCpa() {
        Map<String, CampaignMetrics> metricsMap = createTestMetrics();

        List<CampaignMetrics> top3 = AdDataAggregator.getTopByCpa(metricsMap, 3);

        assertEquals(3, top3.size());
        // CMP003: CPA = 50.0/50 = 1.0
        assertEquals("CMP003", top3.get(0).getCampaignId());
        // CMP001: CPA = 93.70/27 ≈ 3.47
        assertEquals("CMP001", top3.get(1).getCampaignId());
        // CMP002: CPA = 28.0/4 = 7.0
        assertEquals("CMP002", top3.get(2).getCampaignId());
    }

    @Test
    @DisplayName("should exclude zero-conversion campaigns from CPA ranking")
    void testCpaExcludesZeroConversions() {
        Map<String, CampaignMetrics> metricsMap = new HashMap<>();

        CampaignMetrics withConversions = new CampaignMetrics("CMP001");
        withConversions.accumulate(10000, 500, 100.0, 10);
        metricsMap.put("CMP001", withConversions);

        CampaignMetrics withoutConversions = new CampaignMetrics("CMP002");
        withoutConversions.accumulate(8000, 200, 50.0, 0);
        metricsMap.put("CMP002", withoutConversions);

        List<CampaignMetrics> topCpa = AdDataAggregator.getTopByCpa(metricsMap, 10);

        assertEquals(1, topCpa.size());
        assertEquals("CMP001", topCpa.get(0).getCampaignId());
    }

    @Test
    @DisplayName("should exclude zero-impression campaigns from CTR ranking")
    void testCtrExcludesZeroImpressions() {
        Map<String, CampaignMetrics> metricsMap = new HashMap<>();

        CampaignMetrics normal = new CampaignMetrics("CMP001");
        normal.accumulate(10000, 500, 100.0, 10);
        metricsMap.put("CMP001", normal);

        CampaignMetrics zeroImpressions = new CampaignMetrics("CMP002");
        // edge case: no impressions
        metricsMap.put("CMP002", zeroImpressions);

        List<CampaignMetrics> topCtr = AdDataAggregator.getTopByCtr(metricsMap, 10);

        assertEquals(1, topCtr.size());
        assertEquals("CMP001", topCtr.get(0).getCampaignId());
    }

    @Test
    @DisplayName("should handle fewer campaigns than requested N")
    void testFewerCampaignsThanN() {
        Map<String, CampaignMetrics> metricsMap = new HashMap<>();

        CampaignMetrics cmp1 = new CampaignMetrics("CMP001");
        cmp1.accumulate(10000, 500, 100.0, 10);
        metricsMap.put("CMP001", cmp1);

        List<CampaignMetrics> top10 = AdDataAggregator.getTopByCtr(metricsMap, 10);

        assertEquals(1, top10.size());
    }

    @Test
    @DisplayName("should parse CLI arguments correctly")
    void testParseArgs() {
        AdDataAggregator.CliArgs args = AdDataAggregator.parseArgs(
                new String[]{"--input", "data.csv", "--output", "out/"});

        assertEquals("data.csv", args.inputPath().toString());
        assertEquals("out", args.outputDir().toString());
        assertFalse(args.parallel());
    }

    @Test
    @DisplayName("should use default output directory when not specified")
    void testDefaultOutputDir() {
        AdDataAggregator.CliArgs args = AdDataAggregator.parseArgs(
                new String[]{"--input", "data.csv"});

        assertEquals("results", args.outputDir().toString());
        assertFalse(args.parallel());
    }

    @Test
    @DisplayName("should throw on missing --input flag")
    void testMissingInput() {
        assertThrows(IllegalArgumentException.class, () ->
                AdDataAggregator.parseArgs(new String[]{"--output", "out/"}));
    }

    @Test
    @DisplayName("should accept short flags -i and -o")
    void testShortFlags() {
        AdDataAggregator.CliArgs args = AdDataAggregator.parseArgs(
                new String[]{"-i", "data.csv", "-o", "out/"});

        assertEquals("data.csv", args.inputPath().toString());
        assertEquals("out", args.outputDir().toString());
    }

    @Test
    @DisplayName("should parse --parallel flag")
    void testParallelFlag() {
        AdDataAggregator.CliArgs args = AdDataAggregator.parseArgs(
                new String[]{"--input", "data.csv", "--parallel"});

        assertTrue(args.parallel());
    }

    private Map<String, CampaignMetrics> createTestMetrics() {
        Map<String, CampaignMetrics> map = new HashMap<>();

        CampaignMetrics cmp1 = new CampaignMetrics("CMP001");
        cmp1.accumulate(12000, 300, 45.50, 12);
        cmp1.accumulate(14000, 340, 48.20, 15);
        map.put("CMP001", cmp1);

        CampaignMetrics cmp2 = new CampaignMetrics("CMP002");
        cmp2.accumulate(8000, 120, 28.00, 4);
        map.put("CMP002", cmp2);

        CampaignMetrics cmp3 = new CampaignMetrics("CMP003");
        cmp3.accumulate(5000, 500, 50.0, 50); // High CTR, Low CPA
        map.put("CMP003", cmp3);

        return map;
    }
}
