#!/bin/bash
set -euo pipefail

# Translate GitHub Action INPUT_* env vars to CLI flags
ARGS="generate"
ARGS="$ARGS --use-cli-git"

[ -n "${INPUT_PROVIDER:-}" ] && ARGS="$ARGS --provider $INPUT_PROVIDER"
[ -n "${INPUT_MODEL:-}" ] && ARGS="$ARGS --model $INPUT_MODEL"
[ -n "${INPUT_API_KEY:-}" ] && ARGS="$ARGS --api-key $INPUT_API_KEY"
[ -n "${INPUT_BASE_URL:-}" ] && ARGS="$ARGS --base-url $INPUT_BASE_URL"
[ -n "${INPUT_BASE_REF:-}" ] && ARGS="$ARGS --base $INPUT_BASE_REF"
[ -n "${INPUT_HEAD_REF:-}" ] && ARGS="$ARGS --head $INPUT_HEAD_REF"
[ -n "${INPUT_OUTPUT_DIR:-}" ] && ARGS="$ARGS --output $INPUT_OUTPUT_DIR"
[ -n "${INPUT_DELIVERY:-}" ] && ARGS="$ARGS --delivery $INPUT_DELIVERY"
[ -n "${INPUT_MAX_TESTS:-}" ] && ARGS="$ARGS --max-tests $INPUT_MAX_TESTS"
[ -n "${INPUT_APP_ID:-}" ] && ARGS="$ARGS --app-id $INPUT_APP_ID"

# Configure git for commits
git config --global user.email "maestro-gen[bot]@users.noreply.github.com"
git config --global user.name "maestro-gen[bot]"
git config --global --add safe.directory "$GITHUB_WORKSPACE"

cd "$GITHUB_WORKSPACE"

echo "Running: maestro-gen $ARGS"
java -jar /app/maestro-gen.jar $ARGS

echo "maestro-gen completed successfully"
