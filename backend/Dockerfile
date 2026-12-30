# Package using the project's Gradle wrapper and Java 21 toolchain.
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace
COPY . .
RUN chmod +x gradlew && ./gradlew --no-daemon bootJar \
    && find build/libs -maxdepth 1 -type f -name '*.jar' ! -name '*-plain.jar' > /tmp/boot-jars \
    && test "$(wc -l < /tmp/boot-jars)" -eq 1 \
    && cp "$(cat /tmp/boot-jars)" /application.jar

# Runtime contains only the executable Spring Boot archive.
FROM eclipse-temurin:21-jre-jammy
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 aiops \
    && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin aiops
WORKDIR /app
COPY --from=build --chown=10001:10001 /application.jar /app/application.jar
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=5 \
    CMD curl -fsS --max-time 4 http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
