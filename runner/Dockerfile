# Hardened, credential-free, network-isolated test runner for NextDeveloper.
# Base image pinned by immutable manifest digest (linux/amd64).
FROM python:3.15-slim@sha256:08a4c22c92b79ec821a7ad49768480039ee5b7accac3955228e75366e30abc8e

RUN groupadd --gid 10001 runner && \
    useradd --uid 10001 --gid 10001 --create-home --shell /usr/sbin/nologin runner

WORKDIR /app
COPY --chown=runner:runner runner/test_runner.py /app/test_runner.py

USER runner
EXPOSE 8090

ENV PYTHONDONTWRITEBYTECODE=1
ENV RUNNER_BIND_HOST=0.0.0.0
ENV RUNNER_PORT=8090

HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 \
    CMD python3 -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8090/health', timeout=2).read()" || exit 1

ENTRYPOINT ["python3", "/app/test_runner.py"]

