FROM gradle:8.13-jdk21 AS build
WORKDIR /workspace
COPY --chown=gradle:gradle . .
RUN gradle installDist --no-daemon --console=plain

FROM build AS test
CMD ["gradle", "test", "--no-daemon", "--console=plain", "--rerun-tasks"]

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
COPY --from=build /workspace/build/install/pr6-bonus-program/ /app/
USER 10001:10001
EXPOSE 8080
CMD ["/app/bin/pr6-bonus-program"]
