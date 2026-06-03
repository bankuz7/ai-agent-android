#!/usr/bin/env bash
set -euo pipefail

# Build a minimal Debian rootfs for Android proot
# Usage: ./build-rootfs.sh [output_dir]

OUTPUT_DIR="${1:-./build/rootfs}"
ROOTFS_DIR=$(mktemp -d)
trap 'rm -rf "$ROOTFS_DIR"' EXIT

DEBIAN_VERSION="bookworm"
MIRROR="http://deb.debian.org/debian"
PACKAGES="bash,coreutils,curl,wget,ca-certificates,openssh-client,vim-tiny,git,jq,python3,nodejs,npm,socat"

echo "==> Debootstrap $DEBIAN_VERSION..."
sudo debootstrap \
  --arch=arm64 \
  --include="$PACKAGES" \
  --variant=minbase \
  "$DEBIAN_VERSION" \
  "$ROOTFS_DIR" \
  "$MIRROR"

echo "==> Cleaning up..."
sudo chroot "$ROOTFS_DIR" apt-get clean
sudo rm -rf "$ROOTFS_DIR/var/lib/apt/lists/*"
sudo rm -rf "$ROOTFS_DIR/var/cache/apt/*"
sudo rm -rf "$ROOTFS_DIR/usr/share/doc"
sudo rm -rf "$ROOTFS_DIR/usr/share/man"
sudo rm -rf "$ROOTFS_DIR/usr/share/locale"
sudo rm -rf "$ROOTFS_DIR/tmp/*"

echo "==> Creating mount points..."
sudo mkdir -p "$ROOTFS_DIR/{proc,sys,dev,host}"

echo "==> Compressing..."
mkdir -p "$OUTPUT_DIR"
sudo tar czf "$OUTPUT_DIR/debian_rootfs.tar.gz" -C "$ROOTFS_DIR" .
sudo chown "$(whoami)" "$OUTPUT_DIR/debian_rootfs.tar.gz"

echo "==> Done: $OUTPUT_DIR/debian_rootfs.tar.gz"
ls -lh "$OUTPUT_DIR/debian_rootfs.tar.gz"
