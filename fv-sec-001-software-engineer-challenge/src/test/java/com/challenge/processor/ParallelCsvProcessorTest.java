package com.challenge.processor;

import com.challenge.model.CampaignMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ParallelCsvProcessor")
class ParallelCsvProcessorTest {

    private ParallelCsvProcessor processor;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        processor = new ParallelCsvProcessor(2); // Use 2 threads for testing
    }

    @Test
    @DisplayName("should process a well-formed CSV file in parallel")
    void testProcessValidCsv() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,8000,120,28.00,4
                CMP001,2025-01-02,14000,340,48.20,15
                CMP003,2025-01-01,5000,60,15.00,3
                CMP002,2025-01-02,8500,150,31.00,5
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertEquals(3, result.size());

        CampaignMetrics cmp001 = result.get("CMP001");
        assertNotNull(cmp001);
        assertEquals(26000, cmp001.getTotalImpressions());
        assertEquals(640, cmp001.getTotalClicks());
        assertEquals(93.70, cmp001.getTotalSpend(), 0.01);
        assertEquals(27, cmp001.getTotalConversions());

        CampaignMetrics cmp002 = result.get("CMP002");
        assertNotNull(cmp002);
        assertEquals(16500, cmp002.getTotalImpressions());
        assertEquals(270, cmp002.getTotalClicks());
        assertEquals(59.00, cmp002.getTotalSpend(), 0.01);
        assertEquals(9, cmp002.getTotalConversions());
    }

    @Test
    @DisplayName("should produce same results as sequential processor")
    void testConsistencyWithSequentialProcessor() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,8000,120,28.00,4
                CMP001,2025-01-02,14000,340,48.20,15
                CMP003,2025-01-01,5000,60,15.00,3
                CMP002,2025-01-02,8500,150,31.00,5
                CMP001,2025-01-03,11000,280,42.00,10
                CMP003,2025-01-02,6000,80,18.50,4
                """);

        // Process with parallel processor
        ParallelCsvProcessor parallelProc = new ParallelCsvProcessor(4);
        Map<String, CampaignMetrics> parallelResult = parallelProc.process(csvFile);

        // Process with sequential processor
        CsvStreamProcessor sequentialProc = new CsvStreamProcessor();
        Map<String, CampaignMetrics> sequentialResult = sequentialProc.process(csvFile);

        // Verify same campaign IDs
        assertEquals(sequentialResult.keySet(), parallelResult.keySet());

        // Verify same aggregated values
        for (String campaignId : sequentialResult.keySet()) {
            CampaignMetrics seqMetrics = sequentialResult.get(campaignId);
            CampaignMetrics parMetrics = parallelResult.get(campaignId);

            assertEquals(seqMetrics.getTotalImpressions(), parMetrics.getTotalImpressions(),
                    "Impressions mismatch for " + campaignId);
            assertEquals(seqMetrics.getTotalClicks(), parMetrics.getTotalClicks(),
                    "Clicks mismatch for " + campaignId);
            assertEquals(seqMetrics.getTotalSpend(), parMetrics.getTotalSpend(), 0.01,
                    "Spend mismatch for " + campaignId);
            assertEquals(seqMetrics.getTotalConversions(), parMetrics.getTotalConversions(),
                    "Conversions mismatch for " + campaignId);
        }
    }

    @Test
    @DisplayName("should skip malformed rows gracefully")
    void testSkipsMalformedRows() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,INVALID,120,28.00,4
                CMP003,2025-01-01,5000,60,15.00,3
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertEquals(2, result.size());
        assertTrue(result.containsKey("CMP001"));
        assertTrue(result.containsKey("CMP003"));
        assertFalse(result.containsKey("CMP002"));

        assertEquals(2, processor.getTotalRowsProcessed());
        assertEquals(1, processor.getSkippedRows());
    }

    @Test
    @DisplayName("should work with single thread")
    void testSingleThread() throws IOException {
        ParallelCsvProcessor singleThreadProc = new ParallelCsvProcessor(1);

        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,8000,120,28.00,4
                """);

        Map<String, CampaignMetrics> result = singleThreadProc.process(csvFile);

        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("should throw IOException for missing file")
    void testThrowsOnMissingFile() {
        Path missingFile = tempDir.resolve("nonexistent.csv");

        assertThrows(IOException.class, () -> processor.process(missingFile));
    }

    private Path createCsvFile(String content) throws IOException {
        Path csvFile = tempDir.resolve("test_parallel_data.csv");
        Files.writeString(csvFile, content);
        return csvFile;
    }
}
