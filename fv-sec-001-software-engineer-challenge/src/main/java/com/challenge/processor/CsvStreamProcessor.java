package com.challenge.processor;

import com.challenge.model.CampaignMetrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Streams a CSV file using Java 8 Parallel Stream API and aggregates campaign metrics.
 * <p>
 * Design decisions:
 * <ul>
 *   <li>Uses {@link Files#lines(Path)}{@code .parallel()} for lazy, constant-memory
 *       streaming with automatic ForkJoinPool work-splitting across all CPU cores.</li>
 *   <li>The stream pipeline is declarative: lines → parallel → skip header → filter → parse → collect.
 *       This makes the data flow self-documenting and easy to reason about.</li>
 *   <li>Uses {@link Collectors#toConcurrentMap} with a merge function to safely aggregate
 *       metrics per campaign across multiple threads in a single pass.</li>
 *   <li>Thread-safe counters ({@link AtomicLong}) track processed/skipped rows.</li>
 *   <li>Malformed rows return {@code null} from the parser and are filtered out,
 *       ensuring robustness on real-world data.</li>
 * </ul>
 * <p>
 * <b>Performance:</b> On multi-core machines with large CSV files (1GB+),
 * parallel streams significantly reduce wall-clock time by distributing
 * parse + validate work across all available CPU cores via the ForkJoinPool.
 */
public class CsvStreamProcessor {

    private static final Logger LOGGER = Logger.getLogger(CsvStreamProcessor.class.getName());
    private static final int EXPECTED_COLUMN_COUNT = 6;

    private final AtomicLong totalRowsProcessed = new AtomicLong(0);
    private final AtomicLong skippedRows = new AtomicLong(0);

    /**
     * Reads the CSV file at the given path and returns aggregated metrics per campaign
     * using a Java 8 Parallel Stream pipeline.
     *
     * <p>Pipeline: {@code lines → parallel() → skip(1) → filter blanks → map(parse) → filter nulls → collect(toConcurrentMap + merge)}
     *
     * @param csvPath path to the input CSV file
     * @return map of campaign_id → aggregated {@link CampaignMetrics}
     * @throws IOException if the file cannot be read
     */
    public Map<String, CampaignMetrics> process(Path csvPath) throws IOException {
        validateInputFile(csvPath);

        // Files.lines() on empty file returns empty stream silently — validate first
        if (Files.size(csvPath) == 0) {
            throw new IOException("CSV file is empty: " + csvPath);
        }

        totalRowsProcessed.set(0);
        skippedRows.set(0);

        // Java 8: Files.lines().parallel() — lazy stream backed by BufferedReader,
        // automatically split across ForkJoinPool threads for parallel processing.
        try (Stream<String> lines = Files.lines(csvPath, StandardCharsets.UTF_8)) {

            Map<String, CampaignMetrics> metricsMap = lines
                    .parallel()                            // ← Enable parallel processing!
                    .skip(1)                               // Skip CSV header row
                    .filter(line -> !line.isBlank())        // Ignore empty/blank lines
                    .map(this::parseRow)                    // Parse each row → CampaignMetrics (null if malformed)
                    .filter(Objects::nonNull)               // Remove malformed rows
                    .collect(Collectors.toConcurrentMap(    // Thread-safe concurrent map collector
                            CampaignMetrics::getCampaignId,   // Key: campaign_id
                            metrics -> metrics,                // Value: the parsed metrics
                            CampaignMetrics::merge             // Merge: accumulate same campaign_id
                    ));

            LOGGER.info(String.format("Processing complete: %,d rows processed, %,d rows skipped, %,d unique campaigns",
                    totalRowsProcessed.get(), skippedRows.get(), metricsMap.size()));

            return metricsMap;
        }
    }

    /**
     * Parses a single CSV row into a {@link CampaignMetrics} object.
     * <p>
     * Returns {@code null} for malformed rows so the stream can filter them out cleanly.
     *
     * @param line a single CSV data line
     * @return parsed metrics, or {@code null} if the row is invalid
     */
    private CampaignMetrics parseRow(String line) {
        String[] fields = line.split(",", -1);

        if (fields.length != EXPECTED_COLUMN_COUNT) {
            logSkipped("Expected " + EXPECTED_COLUMN_COUNT + " columns but found " + fields.length);
            return null;
        }

        try {
            String campaignId = fields[0].trim();
            // fields[1] is date — not needed for aggregation
            long impressions = parseLong(fields[2].trim(), "impressions");
            long clicks      = parseLong(fields[3].trim(), "clicks");
            double spend      = parseDouble(fields[4].trim(), "spend");
            long conversions  = parseLong(fields[5].trim(), "conversions");

            // Validate non-negative business constraints
            if (impressions < 0 || clicks < 0 || conversions < 0 || spend < 0) {
                throw new IllegalArgumentException("Negative value detected");
            }

            CampaignMetrics metrics = new CampaignMetrics(campaignId);
            metrics.accumulate(impressions, clicks, spend, conversions);

            totalRowsProcessed.incrementAndGet();
            return metrics;

        } catch (IllegalArgumentException e) {
            logSkipped(e.getMessage());
            return null;
        }
    }

    /**
     * Logs a skipped row warning, suppressing after 10 warnings to avoid log flooding.
     */
    private void logSkipped(String reason) {
        long count = skippedRows.incrementAndGet();
        if (count <= 10) {
            LOGGER.warning("Skipping malformed row: " + reason);
        } else if (count == 11) {
            LOGGER.warning("Suppressing further malformed row warnings...");
        }
    }

    private void validateInputFile(Path csvPath) throws IOException {
        if (!Files.exists(csvPath)) {
            throw new IOException("Input file not found: " + csvPath);
        }
        if (!Files.isRegularFile(csvPath)) {
            throw new IOException("Input path is not a regular file: " + csvPath);
        }
        if (!Files.isReadable(csvPath)) {
            throw new IOException("Input file is not readable: " + csvPath);
        }
    }

    private long parseLong(String value, String fieldName) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + fieldName + " value: '" + value + "'");
        }
    }

    private double parseDouble(String value, String fieldName) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + fieldName + " value: '" + value + "'");
        }
    }

    public long getTotalRowsProcessed() {
        return totalRowsProcessed.get();
    }

    public long getSkippedRows() {
        return skippedRows.get();
    }
}
