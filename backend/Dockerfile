# Build context: repository root (checkstyle.xml lives there).
FROM gradle:9.9.4-jdk25 AS gradle

FROM eclipse-temurin:25-jdk AS build
RUN apt-get update && apt-get install -y --no-install-recommends make python3 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=gradle /opt/gradle /opt/gradle
ENV PATH="/opt/gradle/bin:${PATH}"
WORKDIR /workspace
COPY checkstyle.xml Makefile ./
COPY backend/build.gradle backend/settings.gradle backend/
RUN mkdir frontend
WORKDIR /workspace/backend
RUN --mount=type=cache,id=flightlog-gradle-cache,target=/root/.gradle,sharing=locked \
    gradle --no-daemon dependencies > /dev/null
COPY backend/src src
COPY tools/aeroclub_sync.py /workspace/tools/aeroclub_sync.py
# Tests and style checks gate the image build.
RUN --mount=type=cache,id=flightlog-gradle-cache,target=/root/.gradle,sharing=locked \
    gradle --no-daemon test checkstyleMain bootJar

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 1001 flightlog
WORKDIR /app
COPY --from=build /workspace/backend/build/libs/*.jar app.jar
USER flightlog
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=30s \
  CMD bash -c 'exec 3<>/dev/tcp/localhost/8080' || exit 1
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "app.jar"]
