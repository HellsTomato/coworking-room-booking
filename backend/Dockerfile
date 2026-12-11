# Build and test inside the image so the host does not need Maven or Java.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Флаги повторов: Maven Central иногда отвечает 429 Too Many Requests на IP
# CI-раннера, и одиночный сбой не должен ломать сборку образа.
ENV MAVEN_OPTS="-Dmaven.wagon.http.retryHandler.count=5 -Dmaven.wagon.http.retryHandler.class=standard -Dmaven.wagon.httpconnectionManager.ttlSeconds=25"

COPY pom.xml ./
RUN mvn --batch-mode --no-transfer-progress dependency:go-offline

COPY src ./src

FROM build AS test
RUN mvn --batch-mode test

FROM build AS package
RUN mvn --batch-mode verify

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN addgroup --system spring && adduser --system --ingroup spring spring
COPY --from=package /workspace/target/room-booking-api-0.1.0-SNAPSHOT.jar app.jar
RUN mkdir /app/data && chown -R spring:spring /app

USER spring
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
