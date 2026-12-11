# Build context: repository root. The OpenAPI contract is generated and not tracked,
# so the contract stage builds it from the backend annotations.
FROM gradle:9.9.3-jdk25 AS gradle

FROM eclipse-temurin:25-jdk AS contract
COPY --from=gradle /opt/gradle /opt/gradle
ENV PATH="/opt/gradle/bin:${PATH}"
WORKDIR /workspace
COPY checkstyle.xml ./
COPY backend/build.gradle backend/settings.gradle backend/
WORKDIR /workspace/backend
RUN --mount=type=cache,id=flightlog-gradle-cache,target=/root/.gradle,sharing=locked \
    gradle --no-daemon dependencies > /dev/null
COPY backend/src src
RUN --mount=type=cache,id=flightlog-gradle-cache,target=/root/.gradle,sharing=locked \
    gradle --no-daemon generateOpenApi

FROM node:26-alpine AS build
WORKDIR /workspace/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
COPY --from=contract /workspace/contracts /workspace/contracts
# The user-guide tests read tracked guide content, the README and the development seed.
COPY Makefile /workspace/Makefile
COPY README.md /workspace/README.md
COPY docs /workspace/docs
COPY backend/src/main/resources/dev/seed.json /workspace/backend/src/main/resources/dev/seed.json
RUN chown -R node:node /workspace
USER node
# Typecheck and tests gate the image build.
RUN npm run typecheck && npm test && npm run build

FROM nginx:1.27-alpine
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/frontend/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=15s --timeout=3s --start-period=5s \
  CMD curl -f http://127.0.0.1:80/ || exit 1
