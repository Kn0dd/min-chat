FROM maven:3.10.2-eclipse-temurin-25 AS build

WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN mvn -B package org.apache.maven.plugins:maven-dependency-plugin:3.11.0:copy-dependencies \
    -DincludeScope=runtime -DexcludeGroupIds=org.openjfx -DoutputDirectory=target/dependency

FROM eclipse-temurin:25-jre-alpine

WORKDIR /app
COPY --chown=10001:10001 --from=build /workspace/target/min-chat-0.1.1-SNAPSHOT.jar /app/app.jar
COPY --chown=10001:10001 --from=build /workspace/target/dependency/ /app/lib/
RUN mkdir -p /app/data /app/logs && chown 10001:10001 /app /app/data /app/logs
USER 10001:10001

EXPOSE 5050
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-cp", "/app/app.jar:/app/lib/*", "org.example.min.server.ServerMain"]