# syntax=docker/dockerfile:1
ARG SERVICE

FROM docker.io/library/maven:3.9-eclipse-temurin-25 AS build
ARG SERVICE
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    test -n "$SERVICE" \
    && mvn --batch-mode --no-transfer-progress -pl "bootstrap/$SERVICE" -am package -Dmaven.test.skip=true \
    && java -Djarmode=tools -jar "bootstrap/$SERVICE/target/$SERVICE-0.0.1-SNAPSHOT.jar" \
        extract --layers --launcher --destination /extracted

FROM docker.io/library/eclipse-temurin:25-jre
RUN groupadd --system --gid 10001 meetspace \
    && useradd --system --uid 10001 --gid meetspace --no-create-home meetspace
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER 10001
ENV SERVER_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
