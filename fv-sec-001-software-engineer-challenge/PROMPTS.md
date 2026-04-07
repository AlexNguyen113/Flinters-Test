# PROMPTS.md — AI Assistant Usage Log

This file documents the prompts I used with an AI coding assistant during development.

---

## Prompt 1 — Requirements Analysis & Architecture

```
Analyze this challenge: process a ~1GB CSV of advertising data.
- Output: top10_ctr.csv (highest CTR), top10_cpa.csv (lowest CPA)
- Language: Java
- Must NOT load entire file into memory
- Propose a clean architecture with separated concerns (parsing, aggregation, output)
- Identify edge cases: zero impressions, zero conversions, negative values, malformed rows
- Suggest optimal data structures for O(1) aggregation lookup
```

---

## Prompt 2 — Implementation

```
Implement the solution with these specs:
- Sequential processor: Java 8 Stream API (Files.lines → skip header → filter blanks → parse → collect toMap with merge)
- Parallel processor: chunk-based file splitting with ExecutorService + RandomAccessFile for true parallel I/O
- Model: CampaignMetrics with accumulate() and merge() for stream reduction
- Error handling: malformed rows return null, filtered by Objects::nonNull
- CLI: --input (required), --output (default: results/), --parallel flag
- No external CSV library — String.split(",", -1) is sufficient
- Comprehensive JUnit 5 tests covering all edge cases
- Dockerfile with multi-stage build (Maven build → JRE runtime)
```

---

## Prompt 3 — Parallel Optimization

```
Optimize the parallel processor:
- Split file into N chunks (N = available CPU cores) using RandomAccessFile
- Align chunk boundaries to newline characters to avoid splitting rows
- Each thread builds its own LOCAL HashMap — zero lock contention
- Merge all local maps into one final result only after all threads complete
- Use AtomicLong for row counters — the only shared mutable state
- Benchmark: generate 10M-row CSV, compare sequential vs parallel on time and memory
```
