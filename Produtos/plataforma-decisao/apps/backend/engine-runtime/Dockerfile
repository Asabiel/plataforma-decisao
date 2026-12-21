FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY control-plane/pom.xml control-plane/pom.xml
COPY decision-core/pom.xml decision-core/pom.xml
COPY engine-runtime/pom.xml engine-runtime/pom.xml
COPY kie-engine-runtime/pom.xml kie-engine-runtime/pom.xml

RUN chmod +x mvnw && ./mvnw -pl engine-runtime -am dependency:go-offline -B

COPY decision-core/src decision-core/src
COPY engine-runtime/src engine-runtime/src

RUN ./mvnw -pl engine-runtime -am package -DskipTests -B

FROM eclipse-temurin:25-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app app

COPY --from=build --chown=app:app /workspace/engine-runtime/target/engine-runtime-*.jar /app/app.jar

USER app
EXPOSE 8081

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
