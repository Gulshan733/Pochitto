#!/usr/bin/env bash
# Builds the computer app (web screens + Java agent). Needs Node 18+, JDK 17+ and Maven.
set -euo pipefail
cd "$(dirname "$0")"
(cd web && npm ci && npm run build)
(cd agent && mvn -q -B package)
mkdir -p dist && cp agent/target/pochitto.jar dist/
echo "Built dist/pochitto.jar"
