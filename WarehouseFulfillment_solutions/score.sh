#!/usr/bin/env sh
# Run the grader (33 JUnit tests) once and print the score. Same as: ./mvnw test
set -e
cd "$(dirname "$0")"
exec sh ./mvnw -q test
