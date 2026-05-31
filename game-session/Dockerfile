# syntax=docker/dockerfile:1.6
FROM bellsoft/liberica-openjdk-alpine:17 AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties /workspace/
COPY gradle /workspace/gradle
COPY game-engine /workspace/game-engine
COPY game-session /workspace/game-session
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew && ./gradlew :game-session:bootJar -x test --no-daemon

FROM bellsoft/liberica-openjre-alpine:17
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/game-session/build/libs/app.jar /app/app.jar
USER app
EXPOSE 8081
ENV JAVA_OPTS=""
ENTRYPOINT ["sh","-c","exec java $JAVA_OPTS -jar /app/app.jar"]
