# ExpoSphere backend image (demo deployment, D-DEMO-7). Built by the host (Render) from this repository.
# Stage 1 builds the jar with Maven; tests are not run here (they need PostgreSQL and run before every push).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package && cp target/exposphere-backend-*.jar /app.jar
# Sample photos prepared once here (full CPU), so a free-plan restart only copies them (DEMO_SAMPLE_CONTENT).
COPY dev-seed ./dev-seed
RUN java -Djava.awt.headless=true -jar /app.jar prepare-sample-photos dev-seed

# Stage 2: Java 21 runtime only. The app runs as the unprivileged user "app"; the entrypoint starts as root only to
# give "app" the media folder (a mounted disk is owned by root), then drops to "app" before Java starts.
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --home-dir /app app
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
COPY --from=build /src/dev-seed /app/dev-seed
COPY docker-entrypoint.sh /app/entrypoint.sh
RUN chmod 0755 /app/entrypoint.sh && chown -R app:app /app
ENV SERVER_PORT=8080 \
    MEDIA_DIR=/var/data/media \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["/app/entrypoint.sh"]
