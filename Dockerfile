# Multi-stage build for NextDeveloper Phase A pilot (ND-01 core + ND-02/03/04 service).
# Base images are pinned by immutable manifest digest for reproducibility.

FROM maven:3.9.9-eclipse-temurin-21-noble@sha256:2fa8b35172589aafa259fe953f4829859169bb0516f28f2b5a027c7c52017bee AS build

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

# Verify ND-01 pure JDK 21 compilation with zero external dependencies, then run full test suite and package.
RUN --mount=type=cache,target=/root/.m2/repository mkdir -p /tmp/nd01-pure-check && \
    javac --release 21 -d /tmp/nd01-pure-check $(find core/src/main/java -name '*.java') && \
    rm -rf /tmp/nd01-pure-check && \
    mvn -B -ntp verify

FROM eclipse-temurin:21-jre-noble@sha256:5112224de7021c323cbd1ba750c49c4366525aaa91d0b24ce8fe8708f78e4600 AS runtime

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
