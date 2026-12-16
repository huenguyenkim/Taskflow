# Build Stage

FROM eclipse-temurin:17-jdk AS build

WORKDIR /app

# Cache Maven dependencies layer
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .
RUN chmod +x mvnw
RUN ./mvnw dependency:go-offline -B -q

# Copy source and build
COPY src ./src
RUN ./mvnw clean package -DskipTests -B -q

# Runtime Stage

FROM eclipse-temurin:17-jre

WORKDIR /app

# Install curl for healthcheck
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

# Create non-root user
RUN groupadd -r taskflow && useradd -r -g taskflow -s /sbin/nologin taskflow

COPY --from=build /app/target/*.jar app.jar

# Health check via Actuator
HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:8081/actuator/health || exit 1

EXPOSE 8080

USER taskflow

ENTRYPOINT ["java","-jar","app.jar"]