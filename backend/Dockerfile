# サーバーのコンテナのイメージ。ビルドの場所は、リポジトリのルート:
#   docker build -f backend/Dockerfile -t material-request:local .
# 基礎のイメージは、引数で差し替えられる（取得の制限があるときの代わり先）。
ARG BUILD_IMAGE=public.ecr.aws/docker/library/gradle:jdk21
ARG RUNTIME_IMAGE=public.ecr.aws/docker/library/eclipse-temurin:21-jre

FROM ${BUILD_IMAGE} AS build
WORKDIR /src
COPY gradlew gradlew.bat ./
COPY gradle ./gradle
COPY backend/settings.gradle.kts backend/build.gradle.kts ./backend/
COPY backend/config ./backend/config
COPY backend/.editorconfig ./backend/.editorconfig
COPY backend/src/main ./backend/src/main
# 試験は、CI の別の段階で実行済み（段階 2）。イメージのビルドでは、実行できる形にまとめるだけにする。
RUN ./gradlew -p backend bootJar -x test --no-daemon \
    && java -Djarmode=tools -jar backend/build/libs/*.jar extract --layers --launcher --destination /layers

FROM ${RUNTIME_IMAGE}
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app --no-create-home app
WORKDIR /app
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER 10001:10001
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
# 通常は、サーバーとして起動する。移行用のタスクは、SPRING_PROFILES_ACTIVE=migrate を渡す。
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
