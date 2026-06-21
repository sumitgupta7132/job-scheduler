# Multi-stage build for smaller image size
FROM maven:3.9 AS builder

WORKDIR /build

# Copy pom.xml and download dependencies (cached layer)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build
COPY . .
RUN mvn clean package -DskipTests

# Final stage - runtime image (lightweight)
FROM eclipse-temurin:17-jre

WORKDIR /app

# Copy built JAR from builder stage
COPY --from=builder /build/target/job-scheduler-1.0.0.jar app.jar

# Health check (using java instead of external tools)
HEALTHCHECK --interval=10s --timeout=5s --retries=3 \
    CMD java -version

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]
EXPOSE 8080
