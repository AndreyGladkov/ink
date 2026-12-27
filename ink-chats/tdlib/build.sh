#!/usr/bin/env bash
# Builds TDLib for Ink Chats into java/ and libs/ next to this script.
# Usage: ANDROID_HOME=… ink-chats/tdlib/build.sh [work directory]
# Needs the Android NDK named below, cmake, ninja, gperf, php, perl and a JDK.
set -euo pipefail

TDLIB_COMMIT=61f2c63ee8aa0020f00d1d937b3eefb47a466767
# TDLib offers 1.1.1 by default, whose license does not go together with the GPL.
OPENSSL_VERSION=openssl-3.0.22
NDK_VERSION=${NDK_VERSION:-28.0.13004108}
ABI=arm64-v8a
API_LEVEL=30

here=$(cd "$(dirname "$0")" && pwd -P)
work=${1:-$(mktemp -d)}
sdk=${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}

mkdir -p "$work/td"
cd "$work/td"
git init -q
if [ "$(git rev-parse -q --verify HEAD || true)" != "$TDLIB_COMMIT" ]; then
  git fetch -q --depth 1 https://github.com/tdlib/td.git "$TDLIB_COMMIT"
fi
git checkout -q -f "$TDLIB_COMMIT"
git apply "$here/no-connections-around-proxy.patch"

cd example/android
# The scripts of TDLib build OpenSSL for every ABI, and their wget may hang on a redirect.
sed -i.orig "s/for ABI in .* ; do/for ABI in $ABI ; do/" build-openssl.sh
sed -i.orig 's/WGET="wget -q"/WGET="curl -sfLO"/' check-environment.sh
[ -d third-party/openssl ] || ./build-openssl.sh "$sdk" "$NDK_VERSION" third-party/openssl "$OPENSSL_VERSION"
./build-tdlib.sh "$sdk" "$NDK_VERSION" third-party/openssl c++_static Java "$API_LEVEL" "$ABI"

mkdir -p "$here/java/org/drinkless/tdlib" "$here/libs/$ABI"
cp tdlib/java/org/drinkless/tdlib/{Client,TdApi}.java "$here/java/org/drinkless/tdlib/"
cp "tdlib/libs/$ABI/libtdjni.so" "$here/libs/$ABI/"
