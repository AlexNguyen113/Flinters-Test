package com.challenge.writer;

import com.challenge.model.CampaignMetrics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CsvResultWriter")
class CsvResultWriterTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("should write CSV with correct header and data rows")
    void testWriteOutput() throws IOException {
        CsvResultWriter writer = new CsvResultWriter();

        CampaignMetrics cmp1 = new CampaignMetrics("CMP042");
        cmp1.accumulate(125000, 6250, 12500.50, 625);

        CampaignMetrics cmp2 = new CampaignMetrics("CMP015");
        cmp2.accumulate(340000, 15300, 30600.25, 1530);

        Path outputFile = tempDir.resolve("output").resolve("test_output.csv");
        writer.write(List.of(cmp1, cmp2), outputFile);

        assertTrue(Files.exists(outputFile));

        List<String> lines = Files.readAllLines(outputFile);
        assertEquals(3, lines.size()); // header + 2 data rows

        assertEquals("campaign_id,total_impressions,total_clicks,total_spend,total_conversions,CTR,CPA", lines.get(0));
        assertEquals("CMP042,125000,6250,12500.50,625,0.0500,20.00", lines.get(1));
        assertEquals("CMP015,340000,15300,30600.25,1530,0.0450,20.00", lines.get(2));
    }

    @Test
    @DisplayName("should write empty CPA for zero-conversion campaigns")
    void testWriteWithZeroConversions() throws IOException {
        CsvResultWriter writer = new CsvResultWriter();

        CampaignMetrics cmp = new CampaignMetrics("CMP099");
        cmp.accumulate(10000, 500, 100.0, 0);

        Path outputFile = tempDir.resolve("test_zero_conv.csv");
        writer.write(List.of(cmp), outputFile);

        List<String> lines = Files.readAllLines(outputFile);
        assertEquals(2, lines.size());
        // CPA should be empty for zero conversions
        assertTrue(lines.get(1).endsWith(","));
    }

    @Test
    @DisplayName("should create parent directories if they don't exist")
    void testCreatesParentDirs() throws IOException {
        CsvResultWriter writer = new CsvResultWriter();
        Path deepPath = tempDir.resolve("a").resolve("b").resolve("c").resolve("output.csv");

        writer.write(List.of(), deepPath);

        assertTrue(Files.exists(deepPath));
    }

    @Test
    @DisplayName("should handle empty list gracefully")
    void testEmptyList() throws IOException {
        CsvResultWriter writer = new CsvResultWriter();
        Path outputFile = tempDir.resolve("empty_output.csv");

        writer.write(List.of(), outputFile);

        List<String> lines = Files.readAllLines(outputFile);
        assertEquals(1, lines.size()); // header only
    }
}
