FROM maven:3.9.11-eclipse-temurin-21@sha256:6fdc855a6ed81d288ca7ca37ac6ff5e9308b612485c0801d70b25a858c83d237 AS build
WORKDIR /workspace
COPY backend backend
COPY database/mongodb/migrations database/mongodb/migrations
RUN mvn -B -f backend/pom.xml package

FROM eclipse-temurin:21-jre@sha256:0b99b3376fbb50dbf9c0af8535fdd5b8eb0d3fdfc8b1e4967f383b6919f6901a
WORKDIR /app
RUN groupadd --system zoo && useradd --system --gid zoo --home-dir /app zoo
COPY --from=build --chown=zoo:zoo /workspace/backend/target/digital-zoo-backend-0.1.0.jar /app/application.jar
USER zoo
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
