#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ROOT_DIR}/.env.local"
LOG_DIR="${ROOT_DIR}/logs"
CHECK_ONLY=false
LAUNCH_DESKTOP=false
OVERRIDE_PORT=""
OVERRIDE_FRONTEND_PORT=""

usage() {
  cat <<EOF
Usage: ./run-all-services.sh [options]

Starts PostgreSQL (pgvector), Micronaut backend API, React frontend, and optionally
the Qt 6 / QML desktop client using local system configuration (.env.local).

Options:
  --check                  Validate prerequisites, config, and ports without starting services
  --desktop                Also launch desktop-qml/build/talentmatch-desktop if built
  --port <port>            Override backend port (default: PORT from .env.local or 8080)
  --frontend-port <port>   Override frontend port (default: FRONTEND_PORT from .env.local or 5173)
  -h, --help               Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --check)
      CHECK_ONLY=true
      shift
      ;;
    --desktop)
      LAUNCH_DESKTOP=true
      shift
      ;;
    --port)
      OVERRIDE_PORT="${2:?Missing value for --port}"
      shift 2
      ;;
    --frontend-port)
      OVERRIDE_FRONTEND_PORT="${2:?Missing value for --frontend-port}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

# Ensure local system configuration wrapper exists without exposing secrets
if [[ ! -f "${ENV_FILE}" ]]; then
  "${ROOT_DIR}/scripts/configure-env.sh"
fi

# shellcheck disable=SC1090
set -a
source "${ENV_FILE}"
set +a

PORT="${OVERRIDE_PORT:-${PORT:-8080}}"
FRONTEND_PORT="${OVERRIDE_FRONTEND_PORT:-${FRONTEND_PORT:-5173}}"
PGVECTOR_PORT="${PGVECTOR_PORT:-5432}"
export PORT FRONTEND_PORT PGVECTOR_PORT

# Preserve agy/system tooling references for child processes
if [[ -n "${AGY_BIN:-}" && -x "${AGY_BIN}" ]]; then
  AGY_DIR="$(dirname "${AGY_BIN}")"
  case ":${PATH}:" in
    *":${AGY_DIR}:"*) ;;
    *) export PATH="${AGY_DIR}:${PATH}" ;;
  esac
fi

port_in_use() {
  local port="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltn "( sport = :${port} )" 2>/dev/null | grep -q ":${port}\b"
  elif command -v lsof >/dev/null 2>&1; then
    lsof -iTCP:"${port}" -sTCP:LISTEN -t >/dev/null 2>&1
  else
    (echo > "/dev/tcp/127.0.0.1/${port}") >/dev/null 2>&1
  fi
}

wait_for_url() {
  local url="$1"
  local label="$2"
  local timeout_sec="$3"
  local elapsed=0
  while (( elapsed < timeout_sec )); do
    if curl -fsS "${url}" >/dev/null 2>&1; then
      echo "[OK] ${label} is ready at ${url}"
      return 0
    fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  echo "[ERROR] Timed out waiting for ${label} at ${url} after ${timeout_sec}s" >&2
  return 1
}

echo "=== TalentMatch AI Service Stack ==="
echo "  Backend URL   : http://localhost:${PORT}"
echo "  Frontend URL  : http://localhost:${FRONTEND_PORT}"
echo "  Postgres Port : ${PGVECTOR_PORT}"
echo "  AGY CLI       : ${AGY_BIN:-not found}"
echo "  OLLAMA_HOST   : ${OLLAMA_HOST:-not set}"
echo "  OPENAI_API_KEY: $([[ -n "${OPENAI_API_KEY:-}" ]] && echo '[configured]' || echo '[not set — deterministic fallback]')"
echo "  DB_PASSWORD   : $([[ -n "${DB_PASSWORD:-}" ]] && echo '[configured]' || echo '[not set]')"

if [[ "${CHECK_ONLY}" == true ]]; then
  missing=0
  for cmd in java node npm curl; do
    if command -v "${cmd}" >/dev/null 2>&1; then
      echo "  [OK] ${cmd} -> $(command -v "${cmd}")"
    else
      echo "  [MISSING] ${cmd}" >&2
      missing=1
    fi
  done
  if command -v docker >/dev/null 2>&1; then
    echo "  [OK] docker -> $(command -v docker)"
  else
    echo "  [WARN] docker not found (required only if PostgreSQL is not already running)"
  fi
  if port_in_use "${PGVECTOR_PORT}"; then
    echo "  [OK] PostgreSQL already listening on :${PGVECTOR_PORT}"
  else
    echo "  [INFO] Port :${PGVECTOR_PORT} is free (will start docker compose pgvector)"
  fi
  if port_in_use "${PORT}"; then
    echo "  [WARN] Backend port :${PORT} is already in use (override with --port <port>)"
  else
    echo "  [OK] Backend port :${PORT} is free"
  fi
  if port_in_use "${FRONTEND_PORT}"; then
    echo "  [WARN] Frontend port :${FRONTEND_PORT} is already in use (override with --frontend-port <port>)"
  else
    echo "  [OK] Frontend port :${FRONTEND_PORT} is free"
  fi
  if [[ -x "${ROOT_DIR}/desktop-qml/build/talentmatch-desktop" ]]; then
    echo "  [OK] Desktop binary found at desktop-qml/build/talentmatch-desktop"
  else
    echo "  [INFO] Desktop binary not built yet (optional --desktop flag)"
  fi
  exit "${missing}"
fi

mkdir -p "${LOG_DIR}"

# Guard against silently colliding with unrelated services
if port_in_use "${PORT}"; then
  echo "[ERROR] Backend port :${PORT} is already in use. Stop it or pass --port <port>." >&2
  exit 1
fi
if port_in_use "${FRONTEND_PORT}"; then
  echo "[ERROR] Frontend port :${FRONTEND_PORT} is already in use. Stop it or pass --frontend-port <port>." >&2
  exit 1
fi

PIDS=()
cleanup() {
  local exit_code=$?
  echo ""
  echo "Stopping services launched by run-all-services.sh..."
  for pid in "${PIDS[@]}"; do
    if kill -0 "${pid}" >/dev/null 2>&1; then
      kill "${pid}" >/dev/null 2>&1 || true
    fi
  done
  wait >/dev/null 2>&1 || true
  exit "${exit_code}"
}
trap cleanup INT TERM EXIT

# 1. PostgreSQL + pgvector
if port_in_use "${PGVECTOR_PORT}"; then
  echo "[OK] Reusing running PostgreSQL listener on :${PGVECTOR_PORT}"
else
  if ! command -v docker >/dev/null 2>&1; then
    echo "[ERROR] PostgreSQL is not listening on :${PGVECTOR_PORT} and docker is unavailable." >&2
    exit 1
  fi
  if [[ -z "${DB_PASSWORD:-}" ]]; then
    echo "[ERROR] DB_PASSWORD must be set in .env.local or your environment to start pgvector via Docker Compose." >&2
    exit 1
  fi
  echo "Starting pgvector via docker compose..."
  (cd "${ROOT_DIR}" && docker compose up -d pgvector)
fi

# 2. Micronaut Backend
echo "Starting Micronaut backend on :${PORT} (log: logs/backend.log)..."
(
  cd "${ROOT_DIR}/resume-matcher"
  if [[ ! -d "target/classes/META-INF/micronaut/io.micronaut.core.beans.BeanIntrospectionReference" ]]; then
    echo "Generating Micronaut entity introspection metadata..."
    ./mvnw clean compile -DskipTests -B
  fi
  exec ./mvnw mn:run -Dmicronaut.server.port="${PORT}"
) >"${LOG_DIR}/backend.log" 2>&1 &
BACKEND_PID=$!
PIDS+=("${BACKEND_PID}")

wait_for_url "http://localhost:${PORT}/api/resumes" "Micronaut backend" 120

# 3. React Frontend
echo "Starting React frontend on :${FRONTEND_PORT} (log: logs/frontend.log)..."
if [[ ! -d "${ROOT_DIR}/my-frontend/node_modules" ]]; then
  echo "Installing frontend dependencies (npm ci)..."
  (cd "${ROOT_DIR}/my-frontend" && npm ci)
fi
(
  cd "${ROOT_DIR}/my-frontend"
  exec npx vite --port "${FRONTEND_PORT}" --strictPort
) >"${LOG_DIR}/frontend.log" 2>&1 &
FRONTEND_PID=$!
PIDS+=("${FRONTEND_PID}")

wait_for_url "http://localhost:${FRONTEND_PORT}/" "React frontend" 60

# 4. Optional Qt 6 / QML Desktop Client
if [[ "${LAUNCH_DESKTOP}" == true ]]; then
  DESKTOP_BIN="${ROOT_DIR}/desktop-qml/build/talentmatch-desktop"
  if [[ -x "${DESKTOP_BIN}" ]]; then
    echo "Launching Qt 6 desktop client (log: logs/desktop.log)..."
    "${DESKTOP_BIN}" >"${LOG_DIR}/desktop.log" 2>&1 &
    DESKTOP_PID=$!
    PIDS+=("${DESKTOP_PID}")
  else
    echo "[WARN] Desktop binary not found at ${DESKTOP_BIN}. Build desktop-qml first." >&2
  fi
fi

echo ""
echo "All requested services are running:"
echo "  • Backend API : http://localhost:${PORT}"
echo "  • Web UI      : http://localhost:${FRONTEND_PORT}"
echo "  • Logs        : ${LOG_DIR}/"
echo "Press Ctrl+C to stop all services started by this script."
echo ""

wait
