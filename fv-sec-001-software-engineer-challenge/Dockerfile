# ---- Build stage ----
FROM maven:3.9-eclipse-temurin-17-alpine AS build

WORKDIR /app
COPY pom.xml .
# Cache dependencies first for faster rebuilds
RUN mvn dependency:go-offline -q

COPY src ./src
RUN mvn clean package -q -DskipTests

# ---- Runtime stage ----
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

COPY --from=build /app/target/ad-data-aggregator-1.0.0.jar app.jar

# Create a non-root user for security
RUN addgroup -S appuser && adduser -S appuser -G appuser
USER appuser

ENTRYPOINT ["java", "-Xmx512m", "-jar", "app.jar"]
CMD ["--help"]
