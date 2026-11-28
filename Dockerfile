# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY messaging ./messaging
COPY service-a ./service-a
COPY service-b ./service-b
ARG SERVICE
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q -pl "$SERVICE" -am package && cp "$SERVICE/target/service.jar" /service.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /service.jar .
ENTRYPOINT ["java", "-jar", "service.jar"]
