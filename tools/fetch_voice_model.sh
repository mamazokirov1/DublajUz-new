#!/usr/bin/env bash
# Ovoz TTS v1 (OvozAI, Apache-2.0) modelini APK ichiga qo'yish uchun yuklab oladi:
#   app/src/main/assets/models/ovoz-tts-v1.onnx
# Model git'ga qo'shilmaydi (.gitignore), CI har build oldidan shu skriptni ishlatadi.
# Telefonda (Termux) ham ishlaydi:  bash tools/fetch_voice_model.sh
set -euo pipefail
cd "$(dirname "$0")/.."

DEST="app/src/main/assets/models/ovoz-tts-v1.onnx"
# Aniq commit (o'zgarmaydi): https://huggingface.co/ali10x/ovoz-tts-v1
REV="e51729e7a62defeb61db6280dec9d36d210cdd41"
URL="https://huggingface.co/ali10x/ovoz-tts-v1/resolve/${REV}/ovoz-tts-v1.onnx"
MIN_BYTES=21000000

size_of() { stat -c %s "$1" 2>/dev/null || stat -f %z "$1" 2>/dev/null || echo 0; }

is_ok() {
  [ -f "$1" ] && [ "$(size_of "$1")" -ge "$MIN_BYTES" ] && python3 tools/check_onnx_complete.py "$1" >/dev/null
}

if is_ok "$DEST"; then
  echo "Ovoz modeli bor va to'liq: $DEST ($(size_of "$DEST") bayt)"
  exit 0
fi

mkdir -p "$(dirname "$DEST")"
rm -f "$DEST" "$DEST.part"
echo "Ovoz modeli yuklanmoqda: $URL"
curl -fL --retry 5 --retry-delay 3 --connect-timeout 30 -o "$DEST.part" "$URL"
if ! is_ok "$DEST.part"; then
  echo "XATO: yuklangan fayl to'liq emas ($(size_of "$DEST.part") bayt). Qayta urinib ko'ring." >&2
  rm -f "$DEST.part"
  exit 1
fi
mv "$DEST.part" "$DEST"
echo "Tayyor: $DEST ($(size_of "$DEST") bayt)"
sha256sum "$DEST" 2>/dev/null || shasum -a 256 "$DEST" || true
