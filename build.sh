#!/usr/bin/env bash
# Builds and unit-tests the module with Maven inside Docker (no local Maven needed).
# Output: omod/target/emar-<version>.omod
# Usage: ./build.sh               -> unit tests + .omod
#        ./build.sh -DskipTests
# The Maven repository is cached in the Docker volume ${EMAR_M2_VOLUME:-emar-m2}.
set -euo pipefail
cd "$(dirname "$0")"
docker run --rm -v "$PWD":/src -v "${EMAR_M2_VOLUME:-emar-m2}":/root/.m2 -w /src maven:3.9-eclipse-temurin-21 \
  mvn -q -B clean package "$@"
ls -l omod/target/*.omod
shasum -a 256 omod/target/*.omod
