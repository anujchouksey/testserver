# Stage 1: Build the Web Interface
FROM node:20-alpine AS web-build
WORKDIR /app
COPY traccar-web/package.json traccar-web/package-lock.json ./
RUN npm ci
COPY traccar-web ./
RUN npm run build

# Stage 2: Build the Java Backend
FROM gradle:jdk17-alpine AS java-build
WORKDIR /home/gradle/src
# Copy Gradle configuration and wrapper first for caching
COPY --chown=gradle:gradle build.gradle settings.gradle gradle.properties* ./
COPY --chown=gradle:gradle gradlew ./
COPY --chown=gradle:gradle gradle/ ./gradle/
# Ensure the wrapper is executable
RUN chmod +x gradlew

# Copy source code
COPY --chown=gradle:gradle src/ ./src/
COPY --chown=gradle:gradle setup/ ./setup/
COPY --chown=gradle:gradle schema/ ./schema/
COPY --chown=gradle:gradle templates/ ./templates/
# Build the application
RUN ./gradlew assemble --no-daemon

# Stage 3: Create the Runtime Image
FROM eclipse-temurin:17-jre-alpine
WORKDIR /opt/traccar

# Create required directories
RUN mkdir -p conf data lib logs web schema templates/translations

# Copy backend artifacts
COPY --from=java-build /home/gradle/src/target/tracker-server.jar .
COPY --from=java-build /home/gradle/src/target/lib/ ./lib/
COPY --from=java-build /home/gradle/src/schema/ ./schema/
COPY --from=java-build /home/gradle/src/templates/ ./templates/

# Copy web artifacts
COPY --from=web-build /app/build/ ./web/
COPY --from=web-build /app/src/resources/l10n/ ./templates/translations/

# Copy default config
COPY --from=java-build /home/gradle/src/setup/traccar.xml ./conf/

# Expose ports
# 8082: Web Interface/API
# 5000-5150: Device Protocol Ports (TCP/UDP)
EXPOSE 8082
EXPOSE 5000-5150/tcp
EXPOSE 5000-5150/udp

# Set volume mount points
VOLUME ["/opt/traccar/data", "/opt/traccar/logs", "/opt/traccar/conf"]

ENTRYPOINT ["java", "-Xms512m", "-Xmx1024m", "-Djava.net.preferIPv4Stack=true"]
CMD ["-jar", "tracker-server.jar", "conf/traccar.xml"]
