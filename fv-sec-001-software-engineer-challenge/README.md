# Ad Data Aggregator

CLI tool that processes large CSV files of advertising data and outputs the top 10 campaigns by CTR and CPA.

## Setup

- Java 17+
- Maven 3.8+

## Build & Run

```bash
# Build
mvn clean package

# Run (sequential)
java -jar target/ad-data-aggregator-1.0.0.jar --input ad_data.csv

# Run (parallel — uses all CPU cores)
java -jar target/ad-data-aggregator-1.0.0.jar --input ad_data.csv --parallel

# Custom output directory
java -jar target/ad-data-aggregator-1.0.0.jar --input ad_data.csv --output results/
```

## Docker

```bash
docker build -t ad-data-aggregator .
docker run -v $(pwd):/data ad-data-aggregator --input /data/ad_data.csv --output /data/results/
```

## Tests

```bash
mvn test    # 35 test cases
```

## Libraries Used

| Library | Purpose |
|---------|---------|
| Java Standard Library (`java.nio`, `java.util.concurrent`) | File I/O, streaming, threading |
| JUnit 5 | Unit testing |

> No external CSV library — `String.split()` is sufficient for this fixed, simple schema.

## Performance (1GB file, 26M rows)

| Mode | Time | Memory |
|------|------|--------|
| Sequential | ~9.76s | ~33 MB |
| Parallel (16 cores) | ~5.60s | ~155 MB |

*Tested on Windows 11, Java 17, SSD.*

## Project Structure

```
src/main/java/com/challenge/
├── AdDataAggregator.java         # Entry point + ranking logic
├── model/
│   └── CampaignMetrics.java      # Aggregation model (CTR, CPA)
├── processor/
│   ├── CsvStreamProcessor.java   # Sequential: parallel stream
│   └── ParallelCsvProcessor.java # Parallel: chunk-based multi-thread I/O
└── writer/
    └── CsvResultWriter.java      # CSV output
```
