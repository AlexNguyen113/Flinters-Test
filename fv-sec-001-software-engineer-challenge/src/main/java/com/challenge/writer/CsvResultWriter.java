package com.challenge.writer;

import com.challenge.model.CampaignMetrics;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Writes aggregated campaign metrics to CSV files.
 * <p>
 * Output format matches the challenge specification exactly:
 * campaign_id,total_impressions,total_clicks,total_spend,total_conversions,CTR,CPA
 */
public class CsvResultWriter {

    private static final String CSV_HEADER = "campaign_id,total_impressions,total_clicks,total_spend,total_conversions,CTR,CPA";

    /**
     * Writes a list of campaign metrics to a CSV file.
     *
     * @param metrics  the sorted list of campaign metrics to write
     * @param filePath the output file path
     * @throws IOException if the file cannot be written
     */
    public void write(List<CampaignMetrics> metrics, Path filePath) throws IOException {
        Files.createDirectories(filePath.getParent());

        try (BufferedWriter writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            writer.write(CSV_HEADER);
            writer.newLine();

            for (CampaignMetrics m : metrics) {
                String cpaValue = m.hasConversions()
                        ? String.format(Locale.US, "%.2f", m.getCpa())
                        : "";

                String line = String.format(Locale.US, "%s,%d,%d,%.2f,%d,%.4f,%s",
                        m.getCampaignId(),
                        m.getTotalImpressions(),
                        m.getTotalClicks(),
                        m.getTotalSpend(),
                        m.getTotalConversions(),
                        m.getCtr(),
                        cpaValue);

                writer.write(line);
                writer.newLine();
            }
        }
    }
}
