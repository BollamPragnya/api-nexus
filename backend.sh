#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"

if [[ ! -r .env ]]; then
  echo "Missing .env. Copy .env.example to .env and configure PostgreSQL and the development keys." >&2
  exit 1
fi

(
  cd backend
  sh ./mvnw -B -ntp -pl nexus-server -am -DskipTests package
)

# Read literal values only. Never execute .env as a shell script.
while IFS= read -r line || [[ -n $line ]]; do
  line=${line%$'\r'}
  [[ $line =~ ^[[:space:]]*(#|$) ]] && continue
  if [[ ! $line =~ ^([a-zA-Z_][a-zA-Z0-9_.-]*)=(.*)$ ]]; then
    echo "Invalid .env entry. Use NAME=value." >&2
    exit 1
  fi
  key=${BASH_REMATCH[1]}
  value=${BASH_REMATCH[2]}
  if [[ $value == \"*\" || $value == \'*\' ]]; then
    value=${value:1:-1}
  fi
  case "$key" in
    nexus.trusted-local-origins) key=NEXUS_TRUSTED_LOCAL_ORIGINS ;;
    *.*|*-*) echo "Unsupported property in .env. Use an environment variable name." >&2; exit 1 ;;
  esac
  export "$key=$value"
done < .env

exec java -jar backend/nexus-server/target/nexus-server-0.0.1-SNAPSHOT.jar
