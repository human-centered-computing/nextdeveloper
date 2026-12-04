# syntax=docker/dockerfile:1
# Frontend implementation is maintained in human-centered-computing/nextdesign.
ARG NEXTDESIGN_IMAGE=hcc/nextdesign-ui:local
FROM ${NEXTDESIGN_IMAGE} AS frontend
FROM nginx:stable-alpine@sha256:8eb04fe3b385090e9aa02961f77398ad09b6bf33ab07f6669a5bb7acce22c0d3
COPY --from=frontend /opt/nextdesign/native/nextdeveloper/public/ /usr/share/nginx/html/
COPY --from=frontend /opt/nextdesign/native/nextdeveloper/nginx/ /etc/nginx/templates/
COPY --from=frontend /usr/share/nginx/html/assets/frontend-version.json /usr/share/nginx/html/assets/frontend-version.json
COPY --from=frontend /opt/nextdesign/theme/ /usr/share/nginx/html/assets/nextdesign/
ENV NEXTDEVELOPER_API_URL=http://nextdeveloper-api:8080
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 CMD wget -qO- http://127.0.0.1/health >/dev/null || exit 1

