#!/usr/bin/env bash
set -euo pipefail

# Regenerates all Android (mdpi..xxxhdpi square & circular), Play Store,
# Windows (.ico), macOS, Linux, and Web PWA icons from the master emblem.
SRC="${1:-app/src/main/res/drawable/ic_ritav_emblem.png}"

if [ ! -f "$SRC" ]; then
  echo "Source icon not found: $SRC" >&2
  exit 1
fi

BASE="app/src/main/res"
mkdir -p assets/icons

for spec in mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192; do
  dir="$BASE/mipmap-${spec%:*}"
  size="${spec#*:}"
  mkdir -p "$dir"
  convert "$SRC" -resize "${size}x${size}!" "PNG32:$dir/ic_launcher.png"
  radius=$((size / 2))
  convert "$SRC" -resize "${size}x${size}!" \
    \( -size "${size}x${size}" xc:none -fill white \
       -draw "circle $radius,$radius $radius,0" \) \
    -alpha set -compose DstIn -composite "PNG32:$dir/ic_launcher_round.png"
done

convert "$SRC" -resize 512x512! "PNG32:assets/icons/playstore_512.png"
convert "$SRC" -resize 1024x1024! "PNG32:assets/icons/desktop_1024.png"
convert "$SRC" -resize 512x512! \
  \( -size 512x512 xc:none -fill white -draw "roundrectangle 0,0 511,511 112,112" \) \
  -alpha set -compose DstIn -composite "PNG32:assets/icons/macos_icon_512.png"
convert "$SRC" -resize 256x256! "PNG32:assets/icons/linux_256.png"
convert "$SRC" -resize 512x512! "PNG32:assets/icons/linux_512.png"
convert "$SRC" -resize 32x32! "PNG32:assets/icons/web_favicon_32.png"
convert "$SRC" -resize 192x192! "PNG32:assets/icons/web_pwa_192.png"
convert "$SRC" -resize 512x512! "PNG32:assets/icons/web_pwa_512.png"
convert "$SRC" -define icon:auto-resize=256,128,64,48,32,16 "assets/icons/windows_app.ico"

echo "Generated all Android, Windows, macOS, Linux, and Web icons successfully."
