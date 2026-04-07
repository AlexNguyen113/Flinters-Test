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

@DisplayName("CsvStreamProcessor")
class CsvStreamProcessorTest {

    private CsvStreamProcessor processor;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        processor = new CsvStreamProcessor();
    }

    @Test
    @DisplayName("should process a well-formed CSV file")
    void testProcessValidCsv() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,8000,120,28.00,4
                CMP001,2025-01-02,14000,340,48.20,15
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertEquals(2, result.size());

        CampaignMetrics cmp001 = result.get("CMP001");
        assertNotNull(cmp001);
        assertEquals(26000, cmp001.getTotalImpressions());
        assertEquals(640, cmp001.getTotalClicks());
        assertEquals(93.70, cmp001.getTotalSpend(), 0.01);
        assertEquals(27, cmp001.getTotalConversions());

        CampaignMetrics cmp002 = result.get("CMP002");
        assertNotNull(cmp002);
        assertEquals(8000, cmp002.getTotalImpressions());
        assertEquals(120, cmp002.getTotalClicks());
        assertEquals(28.00, cmp002.getTotalSpend(), 0.01);
        assertEquals(4, cmp002.getTotalConversions());
    }

    @Test
    @DisplayName("should skip malformed rows gracefully")
    void testSkipsMalformedRows() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                CMP002,2025-01-01,INVALID,120,28.00,4
                CMP003,2025-01-01,5000,60,15.00,3
                BAD_ROW_MISSING_COLUMNS
                CMP001,2025-01-02,14000,340,48.20,15
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertEquals(2, result.size()); // CMP001, CMP003 — CMP002 had invalid data
        assertTrue(result.containsKey("CMP001"));
        assertTrue(result.containsKey("CMP003"));
        assertFalse(result.containsKey("CMP002"));

        assertEquals(3, processor.getTotalRowsProcessed());
        assertEquals(2, processor.getSkippedRows());
    }

    @Test
    @DisplayName("should skip blank lines")
    void testSkipsBlankLines() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,12
                
                CMP002,2025-01-01,8000,120,28.00,4
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertEquals(2, result.size());
        assertEquals(2, processor.getTotalRowsProcessed());
        assertEquals(0, processor.getSkippedRows());
    }

    @Test
    @DisplayName("should reject negative values")
    void testRejectsNegativeValues() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,-100,300,45.50,12
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertTrue(result.isEmpty());
        assertEquals(1, processor.getSkippedRows());
    }

    @Test
    @DisplayName("should throw IOException for missing file")
    void testThrowsOnMissingFile() {
        Path missingFile = tempDir.resolve("nonexistent.csv");

        assertThrows(IOException.class, () -> processor.process(missingFile));
    }

    @Test
    @DisplayName("should throw IOException for empty file")
    void testThrowsOnEmptyFile() throws IOException {
        Path emptyFile = tempDir.resolve("empty.csv");
        Files.createFile(emptyFile);

        assertThrows(IOException.class, () -> processor.process(emptyFile));
    }

    @Test
    @DisplayName("should handle file with header only")
    void testHeaderOnly() throws IOException {
        Path csvFile = createCsvFile("campaign_id,date,impressions,clicks,spend,conversions\n");

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        assertTrue(result.isEmpty());
        assertEquals(0, processor.getTotalRowsProcessed());
    }

    @Test
    @DisplayName("should handle campaigns with zero conversions")
    void testZeroConversions() throws IOException {
        Path csvFile = createCsvFile("""
                campaign_id,date,impressions,clicks,spend,conversions
                CMP001,2025-01-01,12000,300,45.50,0
                """);

        Map<String, CampaignMetrics> result = processor.process(csvFile);

        CampaignMetrics metrics = result.get("CMP001");
        assertNotNull(metrics);
        assertEquals(0, metrics.getTotalConversions());
        assertFalse(metrics.hasConversions());
        assertTrue(Double.isNaN(metrics.getCpa()));
    }

    private Path createCsvFile(String content) throws IOException {
        Path csvFile = tempDir.resolve("test_data.csv");
        Files.writeString(csvFile, content);
        return csvFile;
    }
}
