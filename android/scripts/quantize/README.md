# int8 models

The app ships 8-bit (int8) builds of two of its three models. They run noticeably faster on phone CPUs and are a third of the size; text detection stays full precision, because no int8 build of it was both faster and as accurate.

| Model in the app | Made from | What is int8 |
|---|---|---|
| `corner_int8.onnx` | DocAligner lcnet100 heatmap | every layer |
| `ocr_rec_int8.onnx` | PP-OCRv5 Latin mobile rec | convolution and matrix layers; the rest stays float |
| `ocr_det.onnx` | PP-OCRv5 mobile det | nothing (original, unmodified) |

Both are ONNX Runtime static QDQ quantisations (per-channel int8 weights, uint8 activations, MinMax calibration). The network and its inputs and outputs are unchanged, so the app's code treats them like the originals.

## Measured (December 2026)

On a Realme RMX3834 (Unisoc, 2× Cortex-A75 + 6× A55), warm runs with 2 threads:

| | Original | int8 |
|---|---:|---:|
| Corner model, one camera frame | 175–180 ms | 133 ms |
| Text reader, one long line (480 px wide) | 175–194 ms | 122 ms |
| Live outline in the camera, whole step | 380 ms (≈2 fps) | 152 ms (≈6 fps) |

Accuracy on the generated evaluation set (80 photos, 1160 text lines, fonts and text not used for calibration):

| | Original | int8 |
|---|---:|---:|
| Corners within 3% of the true position | 70/80 | 76/80 |
| Text reader, character error rate | 0.035% | 0.072% |
| Text reader, lines read exactly right | 1146/1160 | 1131/1160 |
| Upright check: confidence gap, upright vs upside down | 0.68 | 0.64 |

The app's instrumented tests (corners, scan → OCR → PDF, straightening) pass with the int8 models, and the test invoice reads exactly as before.

Tried and rejected: int8 text detection (all layers: 35% faster but found far fewer words; conv-only: no faster), signed activations (no faster), XNNPACK (no faster, and it crashed on the text reader).

## Rebuilding

```bash
bash ../fetch_models.sh --originals   # the full-precision models, into originals/
bash build.sh                         # generates test images, quantises, prints accuracy and checksums
bash build.sh --install               # same, then copies the results into the app's assets
```

`data.py` draws its test images with Windows' standard fonts (Arial, Times New Roman, Georgia…). On another system set `PLAINPAGE_FONTS` to a folder holding the same font files. After `--install`, update the two checksums in `../fetch_models.sh`.

Files: `data.py` (labelled synthetic photos, pages and text lines), `common.py` (model inputs and outputs prepared as the app does), `quant.py` (quantisation), `evaluate.py` (accuracy against the truth and against the originals).
