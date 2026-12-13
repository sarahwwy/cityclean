#!/usr/bin/env bash
set -euo pipefail

# CityClean SaaS Safe Restore Script
# Defaults to --dry-run (verifies SHA-256 checksums & SQL archive integrity).
# Pass --confirm to execute live MySQL restoration into target database.

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <backup_dir> [--dry-run | --confirm]" >&2
  exit 1
fi

BACKUP_DIR="$1"
MODE="${2:---dry-run}"

MYSQL_CONTAINER="${MYSQL_CONTAINER:-cityclean-mysql}"
MYSQL_DB="${MYSQL_DB:-cityclean}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-root123}"

if [[ ! -d "${BACKUP_DIR}" ]]; then
  echo "[ERROR] Backup directory not found: ${BACKUP_DIR}" >&2
  exit 1
fi

if [[ ! -f "${BACKUP_DIR}/checksums.sha256" ]]; then
  echo "[ERROR] Missing checksums.sha256 in ${BACKUP_DIR}" >&2
  exit 1
fi

echo "[CityClean Restore] Verifying SHA-256 checksums in ${BACKUP_DIR}..."
(
  cd "${BACKUP_DIR}"
  sha256sum -c checksums.sha256
)

MYSQL_DUMP="$(ls "${BACKUP_DIR}"/mysql_*.sql.gz | head -n 1)"
if [[ ! -f "${MYSQL_DUMP}" ]]; then
  echo "[ERROR] No mysql_*.sql.gz found in ${BACKUP_DIR}" >&2
  exit 1
fi

echo "[CityClean Restore] Testing gzip archive integrity..."
gzip -t "${MYSQL_DUMP}"
TABLE_COUNT="$(gzip -dc "${MYSQL_DUMP}" | grep -c '^CREATE TABLE ' || true)"
echo "                    Archive OK! Detected ${TABLE_COUNT} CREATE TABLE statements."

if [[ "${MODE}" != "--confirm" ]]; then
  echo "[CityClean Restore] DRY-RUN PASSED. Re-run with '--confirm' to restore into database '${MYSQL_DB}'."
  exit 0
fi

echo "[CityClean Restore] Executing LIVE restore into MySQL database '${MYSQL_DB}'..."
gzip -dc "${MYSQL_DUMP}" | docker exec -i "${MYSQL_CONTAINER}" sh -c \
  "MYSQL_PWD='${MYSQL_PASSWORD}' mysql -u'${MYSQL_USER}' '${MYSQL_DB}'"

echo "[CityClean Restore] LIVE RESTORE COMPLETE for '${MYSQL_DB}'."
