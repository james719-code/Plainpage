#!/usr/bin/env bash
# Gets Plainpage's open-source on-device models ready in app/src/main/assets/models.
# Every file is pinned by SHA-256; the script fails if anything does not match.
#
#   ocr_det.onnx        PaddleOCR PP-OCRv5 mobile det (Apache-2.0), downloaded, used unmodified
#                       https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx
#   corner_int8.onnx    int8 build of DocAligner lcnet100 heatmap (Apache-2.0), committed
#   ocr_rec_int8.onnx   int8 build of PaddleOCR PP-OCRv5 latin mobile rec (Apache-2.0), committed
#   (latin_dict.txt, the recogniser's character list, is small and committed.)
#
# The int8 files are made from the original models by scripts/quantize (see its README).
#   --originals   also download those originals into scripts/quantize/originals, to rebuild them.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="app/src/main/assets/models"
ORIG="scripts/quantize/originals"
mkdir -p "$OUT"

fetch() { # dest url sha256
  local dest="$1" url="$2" sum="$3"
  if [ -f "$dest" ] && echo "$sum  $dest" | sha256sum -c --status 2>/dev/null; then
    echo "ok      $dest"; return
  fi
  echo "fetch   $dest"
  mkdir -p "$(dirname "$dest")"
  curl -fL --retry 3 -o "$dest.part" "$url"
  echo "$sum  $dest.part" | sha256sum -c --status || { echo "checksum mismatch for $dest" >&2; rm -f "$dest.part"; exit 1; }
  mv "$dest.part" "$dest"
}

check() { # committed file, sha256
  echo "$2  $1" | sha256sum -c --status 2>/dev/null || { echo "missing or changed: $1 (rebuild with scripts/quantize, then update its checksum here)" >&2; exit 1; }
  echo "ok      $1"
}

fetch "$OUT/ocr_det.onnx" "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.onnx" \
  a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d
check "$OUT/corner_int8.onnx" 72161d22ba03ad6a6f15233ce1d6507b3f83110c4aaa8acfd3644c3ba87c2250
check "$OUT/ocr_rec_int8.onnx" 36489098ccca515d25e0bcff3c0063b3c67dc48a15783e6913c3c1ccc85d2a7e

# The full-precision corner and text-reading models are no longer shipped; drop old copies so
# they don't end up in the app.
rm -f "$OUT/corner.onnx" "$OUT/ocr_rec.onnx"

if [ "${1:-}" = "--originals" ]; then
  fetch "$ORIG/corner.onnx" "https://drive.usercontent.google.com/download?id=1IlbLPkCv-TdaBLOPh_4J97P1_KHYYJ7a&export=download&confirm=t" \
    f4117b786e3a18470f3865c93f3c2bd69d9b998edd60f385574a5c665e79594e
  fetch "$ORIG/ocr_rec.onnx" "https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx/resolve/main/inference.onnx" \
    7888113072263cb471b93f66dd5e2ad70548dc526fa1ace760d0d973dd121498
  cp "$OUT/ocr_det.onnx" "$ORIG/ocr_det.onnx"
fi
echo "Models ready in $OUT"
