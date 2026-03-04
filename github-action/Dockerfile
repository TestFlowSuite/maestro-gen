## Build stage
FROM gradle:8.10-jdk17 AS builder

WORKDIR /app
COPY .. .
RUN gradle :cli:shadowJar --no-daemon

## Runtime stage
FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache git bash

# Install GitHub CLI
RUN apk add --no-cache github-cli

COPY --from=builder /app/cli/build/libs/maestro-gen.jar /app/maestro-gen.jar
COPY github-action/entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh

ENTRYPOINT ["/entrypoint.sh"]
