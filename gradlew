#!/bin/sh
set -eu
VERSION=8.10.2
BASE="${GRADLE_USER_HOME:-$HOME/.gradle}/localcodebox-bootstrap/gradle-$VERSION"
if [ ! -x "$BASE/bin/gradle" ]; then
  mkdir -p "$(dirname "$BASE")"
  ARCHIVE="${TMPDIR:-/tmp}/gradle-$VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then curl -fL "https://services.gradle.org/distributions/gradle-$VERSION-bin.zip" -o "$ARCHIVE"
  elif command -v wget >/dev/null 2>&1; then wget -O "$ARCHIVE" "https://services.gradle.org/distributions/gradle-$VERSION-bin.zip"
  else echo 'Install curl or wget to bootstrap Gradle.' >&2; exit 1; fi
  command -v unzip >/dev/null 2>&1 || { echo 'Install unzip to bootstrap Gradle.' >&2; exit 1; }
  unzip -q "$ARCHIVE" -d "$(dirname "$BASE")"
fi
exec "$BASE/bin/gradle" "$@"
