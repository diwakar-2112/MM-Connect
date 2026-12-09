# Build on a developer/CI machine, not the 1 GB Lightsail server.
FROM maven:3.9.16-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
COPY src/main/ ./src/main/
# .dockerignore excludes local settings, test pages and Firebase credentials.
# CI must run approved tests separately; this stage packages the application.
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 mmconnect \
    && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin mmconnect
WORKDIR /app
COPY --from=build --chown=10001:10001 /build/target/api-0.0.1-SNAPSHOT.jar /app/api.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD curl --fail --silent --max-time 4 http://127.0.0.1:8080/actuator/health > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/api.jar", "--spring.profiles.active=prod"]
