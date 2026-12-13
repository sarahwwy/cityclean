#!/usr/bin/env bash
set -euo pipefail

# CityClean SaaS Production Backup Script
# Backs up MySQL 8 (logical snapshot), Redis RDB, and MinIO bucket data,
# generates SHA-256 checksums + manifest.json, and prunes old backups.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

BACKUP_BASE_DIR="${BACKUP_BASE_DIR:-${PROJECT_ROOT}/deploy/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

MYSQL_CONTAINER="${MYSQL_CONTAINER:-cityclean-mysql}"
MYSQL_DB="${MYSQL_DB:-cityclean}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-root123}"

REDIS_CONTAINER="${REDIS_CONTAINER:-cityclean-redis}"
MINIO_CONTAINER="${MINIO_CONTAINER:-cityclean-minio}"

TIMESTAMP="$(date -u +%Y%m%d_%H%M%S)"
TARGET_DIR="${BACKUP_BASE_DIR}/${TIMESTAMP}"
mkdir -p "${TARGET_DIR}"

echo "[CityClean Backup] Starting backup at ${TIMESTAMP} -> ${TARGET_DIR}"

# 1. MySQL 8 consistent logical dump
MYSQL_DUMP="${TARGET_DIR}/mysql_${MYSQL_DB}.sql.gz"
echo "[1/4] Dumping MySQL database '${MYSQL_DB}' from container '${MYSQL_CONTAINER}'..."
docker exec "${MYSQL_CONTAINER}" sh -c \
  "MYSQL_PWD='${MYSQL_PASSWORD}' mysqldump -u'${MYSQL_USER}' --single-transaction --routines --triggers --quick --hex-blob '${MYSQL_DB}'" \
  | gzip -9 > "${MYSQL_DUMP}"

if [[ ! -s "${MYSQL_DUMP}" ]]; then
  echo "[ERROR] MySQL dump file is empty!" >&2
  exit 1
fi
MYSQL_SIZE_BYTES="$(stat -c%s "${MYSQL_DUMP}")"
echo "      MySQL dump complete (${MYSQL_SIZE_BYTES} bytes)."

# 2. Redis RDB snapshot
REDIS_OUT="${TARGET_DIR}/redis_dump.rdb"
REDIS_STATUS="SKIPPED"
echo "[2/4] Capturing Redis snapshot from '${REDIS_CONTAINER}'..."
if docker ps --format '{{.Names}}' | grep -qx "${REDIS_CONTAINER}"; then
  docker exec "${REDIS_CONTAINER}" redis-cli SAVE >/dev/null 2>&1 || true
  if docker cp "${REDIS_CONTAINER}:/data/dump.rdb" "${REDIS_OUT}" 2>/dev/null; then
    REDIS_STATUS="OK"
    echo "      Redis snapshot copied ($(stat -c%s "${REDIS_OUT}") bytes)."
  else
    echo "      [WARN] Redis dump.rdb not found in /data (empty instance?)."
  fi
fi

# 3. MinIO object storage archive
MINIO_OUT="${TARGET_DIR}/minio_data.tar.gz"
MINIO_STATUS="SKIPPED"
echo "[3/4] Archiving MinIO object data from '${MINIO_CONTAINER}'..."
if docker ps --format '{{.Names}}' | grep -qx "${MINIO_CONTAINER}"; then
  MINIO_DATA_DIR="$(docker exec "${MINIO_CONTAINER}" sh -c 'if [ -d /bitnami/minio/data ]; then echo /bitnami/minio/data; elif [ -d /data ]; then echo /data; fi')"
  if [[ -n "${MINIO_DATA_DIR}" ]]; then
    docker exec "${MINIO_CONTAINER}" tar -czf - -C "${MINIO_DATA_DIR}" . > "${MINIO_OUT}" 2>/dev/null || true
    if [[ -s "${MINIO_OUT}" ]]; then
      MINIO_STATUS="OK"
      echo "      MinIO archive complete ($(stat -c%s "${MINIO_OUT}") bytes)."
    fi
  fi
fi

# 4. Generate SHA-256 checksums and manifest.json
echo "[4/4] Generating SHA-256 checksums and manifest..."
(
  cd "${TARGET_DIR}"
  sha256sum mysql_*.sql.gz $(ls redis_dump.rdb minio_data.tar.gz 2>/dev/null || true) > checksums.sha256
)

cat > "${TARGET_DIR}/manifest.json" <<EOF
{
  "timestampUtc": "${TIMESTAMP}",
  "mysqlDatabase": "${MYSQL_DB}",
  "mysqlDumpBytes": ${MYSQL_SIZE_BYTES},
  "redisStatus": "${REDIS_STATUS}",
  "minioStatus": "${MINIO_STATUS}",
  "retentionDays": ${RETENTION_DAYS}
}
EOF

# Prune backups older than RETENTION_DAYS
find "${BACKUP_BASE_DIR}" -mindepth 1 -maxdepth 1 -type d -mtime +"${RETENTION_DAYS}" -exec rm -rf {} + 2>/dev/null || true

echo "[CityClean Backup] SUCCESS -> ${TARGET_DIR}"
cat "${TARGET_DIR}/manifest.json"
