# Runtime image for the Firmly backend.
#
# The app is built outside Docker (building inside would need the Android SDK, because Gradle
# configures the :app module too):
#   sh ./gradlew :server:installDist
# deploy/deploy.sh does that and copies the result to the VPS.
FROM eclipse-temurin:21-jre-alpine

RUN addgroup -S firmly && adduser -S -G firmly firmly

WORKDIR /app
COPY build/install/server/ /app/

USER firmly
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/health || exit 1

ENTRYPOINT ["/app/bin/server"]
