# ============================================================================
# Stage 1: Build Application with Maven Wrapper
# ============================================================================
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace

# Copy Maven wrapper and POM first for layer caching
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN ./mvnw dependency:go-offline -B

# Copy application source code and build jar
COPY src/ src/
RUN ./mvnw clean package -DskipTests -B

# ============================================================================
# Stage 2: Minimal JRE Runtime
# ============================================================================
FROM eclipse-temurin:21-jre
WORKDIR /app

# Create a non-root group and user
RUN groupadd -r capsule && useradd -r -g capsule capsule

# Copy built JAR from builder stage
COPY --from=builder /workspace/target/capsule-backend-*.jar app.jar

# Create directory for encrypted storage and set permissions for non-root user
RUN mkdir -p /var/capsule/storage && chown -R capsule:capsule /var/capsule

# Set ownership
RUN chown -R capsule:capsule /app

USER capsule:capsule

EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC"

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD curl -f http://localhost:8080/api/v1/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
