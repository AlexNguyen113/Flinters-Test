package com.challenge;

import com.challenge.model.CampaignMetrics;
import com.challenge.processor.CsvStreamProcessor;
import com.challenge.processor.ParallelCsvProcessor;
import com.challenge.writer.CsvResultWriter;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.stream.Collectors;

/**
 * CLI entry point for the Ad Data Aggregator.
 * <p>
 * Processes a large CSV file of advertising data and produces:
 * <ul>
 *   <li>{@code top10_ctr.csv} — Top 10 campaigns by Click-Through Rate (highest first)</li>
 *   <li>{@code top10_cpa.csv} — Top 10 campaigns by Cost Per Acquisition (lowest first)</li>
 * </ul>
 *
 * <h3>Usage:</h3>
 * <pre>java -jar ad-data-aggregator.jar --input ad_data.csv --output results/</pre>
 * <pre>java -jar ad-data-aggregator.jar --input ad_data.csv --parallel</pre>
 */
public class AdDataAggregator {

    private static final Logger LOGGER = Logger.getLogger(AdDataAggregator.class.getName());
    private static final int TOP_N = 10;

    public static void main(String[] args) {
        configureLogging();

        CliArgs cliArgs;
        try {
            cliArgs = parseArgs(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            printUsage();
            System.exit(1);
            return;
        }

        try {
            run(cliArgs.inputPath, cliArgs.outputDir, cliArgs.parallel);
        } catch (IOException e) {
            LOGGER.severe("Fatal error: " + e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Core orchestration method — separated from main() for testability.
     */
    static void run(Path inputPath, Path outputDir, boolean parallel) throws IOException {
        LOGGER.info("Starting Ad Data Aggregator");
        LOGGER.info("Input file: " + inputPath.toAbsolutePath());
        LOGGER.info("Output directory: " + outputDir.toAbsolutePath());
        LOGGER.info("Processing mode: " + (parallel ? "PARALLEL (multi-threaded)" : "SEQUENTIAL (single-threaded)"));

        // Track performance
        long startTime = System.nanoTime();
        Runtime runtime = Runtime.getRuntime();
        runtime.gc(); // Baseline GC for accurate memory measurement
        long startMemory = runtime.totalMemory() - runtime.freeMemory();

        // Phase 1: Stream and aggregate
        LOGGER.info("Phase 1: Processing CSV data...");

        Map<String, CampaignMetrics> metricsMap;
        long rowsProcessed;
        long rowsSkipped;

        if (parallel) {
            int cores = runtime.availableProcessors();
            LOGGER.info("Available CPU cores: " + cores);
            ParallelCsvProcessor processor = new ParallelCsvProcessor(cores);
            metricsMap = processor.process(inputPath);
            rowsProcessed = processor.getTotalRowsProcessed();
            rowsSkipped = processor.getSkippedRows();
        } else {
            CsvStreamProcessor processor = new CsvStreamProcessor();
            metricsMap = processor.process(inputPath);
            rowsProcessed = processor.getTotalRowsProcessed();
            rowsSkipped = processor.getSkippedRows();
        }

        long afterProcessTime = System.nanoTime();
        LOGGER.info(String.format("Aggregation completed in %.2f seconds", (afterProcessTime - startTime) / 1e9));

        // Phase 2: Compute top-10 rankings
        LOGGER.info("Phase 2: Computing top-10 rankings...");
        List<CampaignMetrics> top10Ctr = getTopByCtr(metricsMap, TOP_N);
        List<CampaignMetrics> top10Cpa = getTopByCpa(metricsMap, TOP_N);

        // Phase 3: Write results
        LOGGER.info("Phase 3: Writing result files...");
        CsvResultWriter writer = new CsvResultWriter();
        Path ctrOutputPath = outputDir.resolve("top10_ctr.csv");
        Path cpaOutputPath = outputDir.resolve("top10_cpa.csv");

        writer.write(top10Ctr, ctrOutputPath);
        writer.write(top10Cpa, cpaOutputPath);

        // Report performance
        long endTime = System.nanoTime();
        long peakMemory = runtime.totalMemory() - runtime.freeMemory();

        LOGGER.info("=== Results ===");
        LOGGER.info("Top 10 CTR written to: " + ctrOutputPath.toAbsolutePath());
        LOGGER.info("Top 10 CPA written to: " + cpaOutputPath.toAbsolutePath());
        LOGGER.info(String.format("Total processing time: %.2f seconds", (endTime - startTime) / 1e9));
        LOGGER.info(String.format("Approximate memory used: %.2f MB", (peakMemory - startMemory) / (1024.0 * 1024.0)));
        LOGGER.info(String.format("Rows processed: %,d | Rows skipped: %,d", rowsProcessed, rowsSkipped));
    }

    /**
     * Returns the top N campaigns with the highest Click-Through Rate.
     * Campaigns with zero impressions are excluded (CTR undefined).
     */
    static List<CampaignMetrics> getTopByCtr(Map<String, CampaignMetrics> metricsMap, int n) {
        return metricsMap.values().stream()
                .filter(m -> m.getTotalImpressions() > 0)
                .sorted(Comparator.comparingDouble(CampaignMetrics::getCtr).reversed())
                .limit(n)
                .collect(Collectors.toList());
    }

    /**
     * Returns the top N campaigns with the lowest Cost Per Acquisition.
     * Campaigns with zero conversions are excluded (CPA undefined).
     */
    static List<CampaignMetrics> getTopByCpa(Map<String, CampaignMetrics> metricsMap, int n) {
        return metricsMap.values().stream()
                .filter(CampaignMetrics::hasConversions)
                .sorted(Comparator.comparingDouble(CampaignMetrics::getCpa))
                .limit(n)
                .collect(Collectors.toList());
    }

    static CliArgs parseArgs(String[] args) {
        String inputPath = null;
        String outputDir = null;
        boolean parallel = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--input", "-i" -> {
                    if (i + 1 >= args.length) throw new IllegalArgumentException("--input requires a file path");
                    inputPath = args[++i];
                }
                case "--output", "-o" -> {
                    if (i + 1 >= args.length) throw new IllegalArgumentException("--output requires a directory path");
                    outputDir = args[++i];
                }
                case "--parallel", "-p" -> parallel = true;
                case "--help", "-h" -> {
                    printUsage();
                    System.exit(0);
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        if (inputPath == null) {
            throw new IllegalArgumentException("--input is required");
        }
        if (outputDir == null) {
            outputDir = "results";
        }

        return new CliArgs(Paths.get(inputPath), Paths.get(outputDir), parallel);
    }

    private static void printUsage() {
        System.err.println("""
                Usage: java -jar ad-data-aggregator.jar --input <csv_file> [--output <dir>] [--parallel]
                
                Options:
                  --input,    -i  Path to the input CSV file (required)
                  --output,   -o  Output directory for result files (default: results/)
                  --parallel, -p  Enable multi-threaded parallel processing
                  --help,     -h  Show this help message
                
                Examples:
                  java -jar ad-data-aggregator.jar --input ad_data.csv --output results/
                  java -jar ad-data-aggregator.jar --input ad_data.csv --parallel
                """);
    }

    private static void configureLogging() {
        Logger rootLogger = Logger.getLogger("com.challenge");
        rootLogger.setLevel(Level.INFO);

        ConsoleHandler handler = new ConsoleHandler();
        handler.setLevel(Level.INFO);
        handler.setFormatter(new SimpleFormatter());
        rootLogger.addHandler(handler);
        rootLogger.setUseParentHandlers(false);
    }

    record CliArgs(Path inputPath, Path outputDir, boolean parallel) {}
}
