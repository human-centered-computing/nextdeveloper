# Multi-stage build for NextDeveloper Phase A pilot (ND-01 core + ND-02/03/04 service).
# Base images are pinned by immutable manifest digest for reproducibility.

FROM maven:3.10.2-eclipse-temurin-25-noble@sha256:683ef25a79a554853a86074418a2c9873edf9feebfca6d305baaddce3f22d42a AS build

ARG MAVEN_MIRROR_URL=""
WORKDIR /workspace

RUN if [ -n "$MAVEN_MIRROR_URL" ]; then \
      mkdir -p /root/.m2 && \
      printf '<settings><mirrors><mirror><id>custom-central</id><url>%s</url><mirrorOf>central</mirrorOf></mirror></mirrors></settings>\n' "$MAVEN_MIRROR_URL" > /root/.m2/settings.xml; \
    fi

COPY pom.xml ./
COPY core/pom.xml core/pom.xml
COPY service/pom.xml service/pom.xml

COPY core/src core/src
COPY service/src service/src

# Verify ND-01 pure JDK 25 compilation with zero external dependencies, then run full test suite and package.
RUN --mount=type=cache,target=/root/.m2/repository mkdir -p /tmp/nd01-pure-check && \
    javac --release 25 -d /tmp/nd01-pure-check $(find core/src/main/java -name '*.java') && \
    rm -rf /tmp/nd01-pure-check && \
    mvn -B -ntp verify

FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd AS runtime

RUN groupadd --gid 10001 nextdev && \
    useradd --uid 10001 --gid 10001 --create-home --shell /usr/sbin/nologin nextdev && \
    apt-get update && apt-get install -y --no-install-recommends curl git python3 && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=build --chown=nextdev:nextdev /workspace/service/target/nextdeveloper-service-*.jar /app/nextdeveloper-service.jar

USER nextdev
EXPOSE 8080

ENV SERVER_ADDRESS=0.0.0.0
ENV SERVER_PORT=8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=6 \
    CMD curl -fsS http://127.0.0.1:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "/app/nextdeveloper-service.jar"]

