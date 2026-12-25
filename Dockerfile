FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml ./
COPY config/checkstyle/checkstyle.xml config/checkstyle/
COPY src/main/ src/main/

# The CI build runs the full test suite before packaging the image.
RUN --mount=type=cache,target=/root/.m2/repository,sharing=locked \
    mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-noble AS runtime
COPY --from=build /build/target/pf-manager-*.jar /opt/pf-manager.jar

# Relative exports go to /app. Only the wallet storage needs a volume.
RUN install -d -m 0750 -o 10001 -g 10001 /app /app/data
WORKDIR /app
USER 10001:10001
VOLUME ["/app/data"]
ENTRYPOINT ["java", "-jar", "/opt/pf-manager.jar"]
