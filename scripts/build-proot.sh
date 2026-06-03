#!/usr/bin/env bash
set -euo pipefail

# Cross-compile proot for Android (aarch64 / x86_64)
# Prerequisites: musl toolchain for target

TARGET="${1:-aarch64-linux-musl}"
BUILD_DIR="$(pwd)/build"
PROOT_VERSION="5.4.0"
PROOT_URL="https://github.com/proot-me/proot/archive/v${PROOT_VERSION}.tar.gz"

mkdir -p "$BUILD_DIR"
WORK_DIR=$(mktemp -d)
trap 'rm -rf "$WORK_DIR"' EXIT

echo "==> Downloading proot v${PROOT_VERSION}..."
curl -sL "$PROOT_URL" | tar xz -C "$WORK_DIR"
cd "$WORK_DIR/proot-${PROOT_VERSION}"

echo "==> Configuring for $TARGET..."
./configure \
  --host="$TARGET" \
  --prefix="$BUILD_DIR/proot-install" \
  --disable-plugins \
  --disable-documentation \
  CFLAGS="-static -Os -flto" \
  LDFLAGS="-static -flto"

echo "==> Building..."
make -j"$(nproc)" LDFLAGS="-all-static"

echo "==> Stripping..."
"${TARGET}-strip" src/proot

echo "==> Output: $BUILD_DIR/proot-${TARGET}"
cp src/proot "$BUILD_DIR/proot-${TARGET}"
echo "Done."
