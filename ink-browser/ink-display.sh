#!/bin/sh
# Builds the Ink Display extension from its own repository, given or next to this one, into the app's assets.
set -eu
source=$(cd "${1:-$(dirname "$0")/../../ink-display}" && pwd)
assets="$(cd "$(dirname "$0")" && pwd)/src/main/assets/ink-display"
(cd "$source" && yarn -s build:ink-browser)
rm -rf "$assets"
mkdir -p "$(dirname "$assets")"
cp -R "$source/.output/firefox-mv3-ink-browser" "$assets"
