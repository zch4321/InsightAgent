# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

ARG MODULE

COPY pom.xml ./pom.xml
COPY common/pom.xml common/pom.xml
COPY gateway/pom.xml gateway/pom.xml
COPY user-service/pom.xml user-service/pom.xml
COPY agent-service/pom.xml agent-service/pom.xml
COPY data-query-service/pom.xml data-query-service/pom.xml

RUN --mount=type=cache,target=/root/.m2 mvn -pl ${MODULE} -am dependency:go-offline

COPY common/src common/src
COPY gateway/src gateway/src
COPY user-service/src user-service/src
COPY agent-service/src agent-service/src
COPY data-query-service/src data-query-service/src

RUN --mount=type=cache,target=/root/.m2 mvn -pl ${MODULE} -am package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app

ARG MODULE
ENV JAVA_OPTS=""

COPY --from=build /workspace/${MODULE}/target/${MODULE}-1.0-SNAPSHOT.jar /app/app.jar

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
