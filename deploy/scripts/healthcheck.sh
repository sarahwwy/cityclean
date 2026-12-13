#!/usr/bin/env bash
set -euo pipefail

# CityClean SaaS Stack Healthcheck Script
# Verifies Docker containers, Spring Boot Actuator /health, and /prometheus metrics.

API_BASE="${API_BASE:-http://localhost:8080}"
CONTAINERS=(cityclean-mysql cityclean-redis cityclean-minio cityclean-rabbitmq)
FAILED=0

echo "=== CityClean SaaS Healthcheck ($(date -u +%Y-%m-%dT%H:%M:%SZ)) ==="

echo "[1/3] Checking Docker infrastructure containers..."
for c in "${CONTAINERS[@]}"; do
  STATE="$(docker inspect -f '{{.State.Status}}' "${c}" 2>/dev/null || echo 'missing')"
  HEALTH="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}n/a{{end}}' "${c}" 2>/dev/null || echo 'n/a')"
  if [[ "${STATE}" == "running" ]]; then
    echo "  [OK]   ${c} (state=${STATE}, health=${HEALTH})"
  else
    echo "  [FAIL] ${c} (state=${STATE})"
    FAILED=1
  fi
done

echo "[2/3] Checking Spring Boot Actuator Health (${API_BASE}/actuator/health)..."
HEALTH_JSON="$(curl -fsS --max-time 5 "${API_BASE}/actuator/health" || true)"
if echo "${HEALTH_JSON}" | grep -q '"status":"UP"'; then
  echo "  [OK]   Backend status=UP"
else
  echo "  [FAIL] Backend health check failed: ${HEALTH_JSON:-unreachable}"
  FAILED=1
fi

echo "[3/3] Checking Prometheus Metrics Export (${API_BASE}/actuator/prometheus)..."
PROM_OUT="$(curl -fsS --max-time 5 "${API_BASE}/actuator/prometheus" || true)"
if echo "${PROM_OUT}" | grep -q 'cityclean_tenants_active'; then
  ACTIVE_VAL="$(echo "${PROM_OUT}" | grep -E '^cityclean_tenants_active(\{| )' | awk '{print $NF}' | head -n 1 || true)"
  echo "  [OK]   Prometheus metrics exported (cityclean_tenants_active=${ACTIVE_VAL:-present})"
else
  echo "  [FAIL] Missing cityclean_tenants_active metric in /actuator/prometheus"
  FAILED=1
fi

if [[ "${FAILED}" -ne 0 ]]; then
  echo "=== RESULT: UNHEALTHY ==="
  exit 1
fi

echo "=== RESULT: ALL SYSTEMS HEALTHY ==="
