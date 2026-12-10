# The default target builds from source. CI supplies a tested JAR to ci-runtime.
FROM maven:3.9.16-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
COPY src/main/ ./src/main/
RUN mvn -B -ntp -Pproduction-image -Dmaven.test.skip=true package

FROM eclipse-temurin:17-jre-jammy AS runtime-base
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 mmconnect \
    && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin mmconnect
WORKDIR /app
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
    CMD curl --fail --silent --max-time 4 http://127.0.0.1:8080/actuator/health > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/api.jar", "--spring.profiles.active=prod"]

FROM runtime-base AS ci-runtime
COPY --from=api-jar --chown=10001:10001 /api.jar /app/api.jar

FROM runtime-base AS runtime
COPY --from=build --chown=10001:10001 /build/target/api-0.0.1-SNAPSHOT.jar /app/api.jar
