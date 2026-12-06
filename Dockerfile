FROM gradle:8.13-jdk21 AS build
WORKDIR /workspace
COPY --chown=gradle:gradle . .
RUN --mount=type=cache,target=/opt/gradle-cache \
    gradle -g /opt/gradle-cache bootJar testClasses resolveTestDependencies --no-daemon --console=plain \
    && cp -a /opt/gradle-cache /opt/test-gradle-cache

FROM build AS test
ENV GRADLE_USER_HOME=/opt/test-gradle-cache
CMD ["gradle", "test", "--offline", "--no-daemon", "--console=plain", "--rerun-tasks"]

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
COPY --from=build /workspace/build/libs/pr6-bonus-program-1.0.0.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
CMD ["java", "-jar", "/app/app.jar"]
