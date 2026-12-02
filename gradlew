#!/usr/bin/env sh
# Lightweight bootstrap wrapper for environments where the standard wrapper JAR
# was not included in the source archive. Downloads the pinned Gradle 8.6 distro.
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.6
if [ -n "${GRADLE_USER_HOME:-}" ]; then BASE="$GRADLE_USER_HOME"; else BASE="$HOME/.gradle"; fi
DIST="$BASE/manual-wrapper/gradle-$GRADLE_VERSION"
if [ ! -x "$DIST/bin/gradle" ]; then
  mkdir -p "$BASE/manual-wrapper"
  ZIP="$BASE/manual-wrapper/gradle-$GRADLE_VERSION-bin.zip"
  if [ ! -s "$ZIP" ]; then
    if command -v curl >/dev/null 2>&1; then curl -fL "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$ZIP"
    elif command -v wget >/dev/null 2>&1; then wget -O "$ZIP" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
    else echo "curl or wget is required to download Gradle $GRADLE_VERSION" >&2; exit 1; fi
  fi
  unzip -q -o "$ZIP" -d "$BASE/manual-wrapper"
fi
exec "$DIST/bin/gradle" -p "$APP_HOME" "$@"
