# syntax=docker/dockerfile:1

FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY video-api/pom.xml video-api/
COPY video-processor/pom.xml video-processor/
COPY notifier/pom.xml notifier/
COPY coverage/pom.xml coverage/
RUN ./mvnw -B -ntp -pl video-processor -am -DskipTests dependency:go-offline
COPY video-processor/src/ video-processor/src/
RUN ./mvnw -B -ntp -pl video-processor -am -DskipTests clean package

FROM mwader/static-ffmpeg:9.1 AS ffmpeg

FROM eclipse-temurin:25-jre
RUN groupadd -g 1001 fiapx && useradd -u 1001 -g 1001 -M -s /usr/sbin/nologin fiapx
COPY --from=ffmpeg /ffmpeg /ffprobe /usr/local/bin/
WORKDIR /deployments
COPY --from=build --chown=1001:1001 /src/video-processor/target/quarkus-app/lib/ lib/
COPY --from=build --chown=1001:1001 /src/video-processor/target/quarkus-app/*.jar ./
COPY --from=build --chown=1001:1001 /src/video-processor/target/quarkus-app/app/ app/
COPY --from=build --chown=1001:1001 /src/video-processor/target/quarkus-app/quarkus/ quarkus/
USER 1001
EXPOSE 8082

# 35 e nao 55: o ffmpeg e processo FILHO no mesmo cgroup do pod (80-200 Mi), entao a JVM
# nao pode reivindicar a maior parte do limite para o heap.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=35", "-jar", "/deployments/quarkus-run.jar"]
