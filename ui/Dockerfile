# syntax=docker/dockerfile:1
FROM nginx:1.27-alpine@sha256:65645c7bb6a0661892a8b03b89d0743208a18dd2f3f17a54ef4b76fb8e2f2a10

ENV NEXTDEVELOPER_API_URL=http://nextdeveloper-api:8080

COPY ui/nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY ui/public /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 \
    CMD wget -qO- http://127.0.0.1/health || exit 1
