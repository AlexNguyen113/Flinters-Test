package com.challenge.processor;

import com.challenge.model.CampaignMetrics;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

/**
 * Processes a large CSV file using true parallel I/O with file chunking.
 * <p>
 * <b>Why this is faster than {@code Files.lines().parallel()}:</b>
 * <ul>
 *   <li>Parallel Stream shares 1 BufferedReader → I/O is still single-threaded.</li>
 *   <li>This approach splits the file into N chunks, each thread opens its OWN
 *       FileInputStream → I/O is truly parallel (the OS can issue multiple disk reads).</li>
 *   <li>Each thread builds its OWN local HashMap → zero lock contention during processing.</li>
 *   <li>Maps are merged only once at the end → minimal synchronization overhead.</li>
 * </ul>
 *
 * <pre>
 * ┌──────────────────────── File (1GB) ────────────────────────┐
 * │  Chunk 1  │  Chunk 2  │  Chunk 3  │  Chunk 4  │  Chunk N  │
 * │ Thread-1  │ Thread-2  │ Thread-3  │ Thread-4  │ Thread-N  │
 * │ own I/O   │ own I/O   │ own I/O   │ own I/O   │ own I/O   │
 * │ own Map   │ own Map   │ own Map   │ own Map   │ own Map   │
 * └───────────┴───────────┴───────────┴───────────┴───────────┘
 *                          ↓ merge all ↓
 *                    ┌─────────────────────┐
 *                    │   Final Result Map   │
 *                    └─────────────────────┘
 * </pre>
 */
public class ParallelCsvProcessor {

    private static final Logger LOGGER = Logger.getLogger(ParallelCsvProcessor.class.getName());
    private static final int EXPECTED_COLUMN_COUNT = 6;

    private final int threadCount;
    private final AtomicLong totalRowsProcessed = new AtomicLong(0);
    private final AtomicLong skippedRows = new AtomicLong(0);

    public ParallelCsvProcessor() {
        this(Runtime.getRuntime().availableProcessors());
    }

    public ParallelCsvProcessor(int threadCount) {
        this.threadCount = Math.max(1, threadCount);
    }

    /**
     * Splits the file into chunks and processes each chunk on a separate thread.
     */
    public Map<String, CampaignMetrics> process(Path csvPath) throws IOException {
        validateInputFile(csvPath);

        totalRowsProcessed.set(0);
        skippedRows.set(0);

        long fileSize = Files.size(csvPath);

        // Step 1: Skip the header line — find where data starts
        long dataStart;
        try (BufferedReader headerReader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String header = headerReader.readLine();
            if (header == null) throw new IOException("CSV file is empty: " + csvPath);
            dataStart = header.getBytes(StandardCharsets.UTF_8).length + 1; // +1 for newline
        }

        // Step 2: Calculate chunk boundaries (aligned to line boundaries)
        List<long[]> chunks = calculateChunks(csvPath, dataStart, fileSize, threadCount);

        LOGGER.info(String.format("File: %.2f MB → %d chunks on %d threads",
                fileSize / (1024.0 * 1024.0), chunks.size(), threadCount));

        // Step 3: Process each chunk in parallel — each thread has its OWN I/O stream
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Future<Map<String, CampaignMetrics>>> futures = new ArrayList<>();

        for (long[] chunk : chunks) {
            futures.add(executor.submit(() -> processChunk(csvPath, chunk[0], chunk[1])));
        }

        // Step 4: Collect results and merge all local maps into one
        Map<String, CampaignMetrics> finalResult = new HashMap<>();

        for (Future<Map<String, CampaignMetrics>> future : futures) {
            try {
                Map<String, CampaignMetrics> localMap = future.get();
                // Merge local map into final result
                localMap.forEach((campaignId, metrics) ->
                        finalResult.merge(campaignId, metrics, CampaignMetrics::merge));
            } catch (InterruptedException | ExecutionException e) {
                throw new IOException("Chunk processing failed: " + e.getMessage(), e);
            }
        }

        executor.shutdown();

        LOGGER.info(String.format("Processing complete: %,d rows processed, %,d rows skipped, %,d unique campaigns",
                totalRowsProcessed.get(), skippedRows.get(), finalResult.size()));

        return finalResult;
    }

    /**
     * Splits the file into N chunks, adjusting boundaries to fall on line endings.
     * Uses RandomAccessFile to peek at byte positions and find the nearest newline.
     */
    private List<long[]> calculateChunks(Path csvPath, long dataStart, long fileSize, int n) throws IOException {
        List<long[]> chunks = new ArrayList<>();
        long chunkSize = (fileSize - dataStart) / n;

        try (RandomAccessFile raf = new RandomAccessFile(csvPath.toFile(), "r")) {
            long start = dataStart;

            for (int i = 0; i < n; i++) {
                long end;
                if (i == n - 1) {
                    end = fileSize; // Last chunk takes the remainder
                } else {
                    // Seek to approximate boundary, then find the next newline
                    end = start + chunkSize;
                    if (end < fileSize) {
                        raf.seek(end);
                        raf.readLine(); // Skip to end of current line
                        end = raf.getFilePointer();
                    }
                }

                if (start < end) {
                    chunks.add(new long[]{start, end});
                }
                start = end;
            }
        }
        return chunks;
    }

    /**
     * Processes one chunk of the file. Opens its OWN FileInputStream — true parallel I/O.
     * Builds a local HashMap — zero lock contention.
     */
    private Map<String, CampaignMetrics> processChunk(Path csvPath, long startByte, long endByte) throws IOException {
        Map<String, CampaignMetrics> localMap = new HashMap<>();

        try (RandomAccessFile raf = new RandomAccessFile(csvPath.toFile(), "r");
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(new ChunkInputStream(raf, startByte, endByte), StandardCharsets.UTF_8))) {

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;

                String[] fields = line.split(",", -1);
                if (fields.length != EXPECTED_COLUMN_COUNT) {
                    skippedRows.incrementAndGet();
                    continue;
                }

                try {
                    String campaignId = fields[0].trim();
                    long impressions = Long.parseLong(fields[2].trim());
                    long clicks      = Long.parseLong(fields[3].trim());
                    double spend     = Double.parseDouble(fields[4].trim());
                    long conversions = Long.parseLong(fields[5].trim());

                    if (impressions < 0 || clicks < 0 || conversions < 0 || spend < 0) {
                        skippedRows.incrementAndGet();
                        continue;
                    }

                    localMap.computeIfAbsent(campaignId, CampaignMetrics::new)
                            .accumulate(impressions, clicks, spend, conversions);

                    totalRowsProcessed.incrementAndGet();

                } catch (NumberFormatException e) {
                    skippedRows.incrementAndGet();
                }
            }
        }
        return localMap;
    }

    private void validateInputFile(Path csvPath) throws IOException {
        if (!Files.exists(csvPath)) {
            throw new IOException("Input file not found: " + csvPath);
        }
        if (!Files.isReadable(csvPath)) {
            throw new IOException("Input file is not readable: " + csvPath);
        }
    }

    public long getTotalRowsProcessed() {
        return totalRowsProcessed.get();
    }

    public long getSkippedRows() {
        return skippedRows.get();
    }

    // ──────────────────────────────────────────────────────────────
    // Simple InputStream that reads only [startByte, endByte) of a file
    // ──────────────────────────────────────────────────────────────

    /**
     * A minimal InputStream wrapper that reads a specific byte range from a RandomAccessFile.
     * This allows each thread to read its own chunk independently.
     */
    private static class ChunkInputStream extends java.io.InputStream {
        private final RandomAccessFile raf;
        private long remaining;

        ChunkInputStream(RandomAccessFile raf, long startByte, long endByte) throws IOException {
            this.raf = raf;
            this.remaining = endByte - startByte;
            raf.seek(startByte);
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) return -1;
            remaining--;
            return raf.read();
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int toRead = (int) Math.min(len, remaining);
            int bytesRead = raf.read(b, off, toRead);
            if (bytesRead > 0) remaining -= bytesRead;
            return bytesRead;
        }
    }
}
