# ==============================================================================
# Stage 1: Build JAR using JDK 21 + Maven Wrapper (cached dependencies layer)
# ==============================================================================
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
RUN ./mvnw -B -DskipTests -q package

# ==============================================================================
# Stage 2: Minimal JRE 21 runtime (no Maven, no compiler, non-root user)
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN apk upgrade --no-cache && addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder /build/target/inventory-api-*.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser

EXPOSE 8080

# Use 75% of container cgroup memory limit instead of host RAM (critical in Docker/ECS!).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=15s --timeout=5s --start-period=35s --retries=4 \
  CMD ["sh", "-c", "wget -qO- http://127.0.0.1:${PORT:-8080}/actuator/health/liveness | grep -q '\"status\":\"UP\"' || exit 1"]

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
