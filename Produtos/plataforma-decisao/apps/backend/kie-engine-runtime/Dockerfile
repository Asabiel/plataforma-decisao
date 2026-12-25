FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY control-plane/pom.xml control-plane/pom.xml
COPY decision-core/pom.xml decision-core/pom.xml
COPY engine-runtime/pom.xml engine-runtime/pom.xml
COPY kie-engine-runtime/pom.xml kie-engine-runtime/pom.xml
COPY decision-gateway/pom.xml decision-gateway/pom.xml

RUN chmod +x mvnw && ./mvnw -pl kie-engine-runtime -am dependency:go-offline -B

COPY decision-core/src decision-core/src
COPY kie-engine-runtime/src kie-engine-runtime/src

RUN ./mvnw -pl kie-engine-runtime -am package -DskipTests -B

FROM eclipse-temurin:25-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app app

COPY --from=build --chown=app:app /workspace/kie-engine-runtime/target/kie-engine-runtime-*.jar /app/app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError -Djava.io.tmpdir=/tmp"

USER app
EXPOSE 8081

HEALTHCHECK --interval=15s --timeout=3s --start-period=20s --retries=3 \
    CMD curl -fsS http://localhost:${SERVER_PORT:-8081}/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
