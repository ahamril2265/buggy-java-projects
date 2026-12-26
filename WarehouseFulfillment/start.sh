#!/usr/bin/env sh
# Warehouse Fulfillment (Spring Boot) - start the whole debug environment
#   the app (your code) + REST API + web UI    http://localhost:8780
#   debugger for your IDE                      localhost:5005
#   live reload, tests and exam timer          (in the web UI)
# Usage: ./start.sh [--no-browser] [--port 9300]
set -e
cd "$(dirname "$0")"
command -v java >/dev/null 2>&1 || { echo "Java was not found. Install a JDK 17 or newer."; exit 1; }

DEBUG="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005"
if (command -v lsof >/dev/null 2>&1 && lsof -iTCP:5005 -sTCP:LISTEN >/dev/null 2>&1); then
  echo "Port 5005 is already in use - starting WITHOUT the debugger."
  DEBUG=""
fi

OPTS="-Dfile.encoding=UTF-8"
while [ $# -gt 0 ]; do
  case "$1" in
    --no-browser) OPTS="$OPTS -Dwarehouse.noBrowser=true" ;;
    --port) OPTS="$OPTS -Dwarehouse.port=$2"; shift ;;
  esac
  shift
done

echo "Starting Warehouse Fulfillment (Spring Boot)..."
exec sh ./mvnw -q spring-boot:run "-Dspring-boot.run.jvmArguments=$DEBUG $OPTS"
