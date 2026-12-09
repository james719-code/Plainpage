#!/usr/bin/env bash
# Rebuilds the app's int8 models from the original ones and checks their accuracy.
#   bash build.sh            build into out/ and print accuracy and checksums
#   bash build.sh --install  also copy them into app/src/main/assets/models
# Needs the originals first: bash ../fetch_models.sh --originals
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -d venv ]; then "${PYTHON:-python}" -m venv venv; fi
PY=venv/bin/python; [ -x "$PY" ] || PY=venv/Scripts/python
"$PY" -m pip install -q -r requirements.txt

[ -f data/eval/meta.json ] || "$PY" data.py
rm -f out/corner_mm.onnx out/ocr_rec_conv.onnx
# Corner model: every layer in int8. Text reader: only convolution and matrix layers (the rest
# stays float), which keeps its reading accuracy close to the original.
"$PY" quant.py corner minmax mm
"$PY" quant.py ocr_rec minmax-conv conv
"$PY" evaluate.py corner fp32 out/corner_mm.onnx
"$PY" evaluate.py ocr_rec fp32 out/ocr_rec_conv.onnx
sha256sum out/corner_mm.onnx out/ocr_rec_conv.onnx

if [ "${1:-}" = "--install" ]; then
  A=../../app/src/main/assets/models
  cp out/corner_mm.onnx "$A/corner_int8.onnx"
  cp out/ocr_rec_conv.onnx "$A/ocr_rec_int8.onnx"
  echo "Installed. Update the two checksums in scripts/fetch_models.sh to match."
fi
