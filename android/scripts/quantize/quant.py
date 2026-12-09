"""int8 (QDQ, static) versions of the three models, calibrated on the 'calib' set.

usage: quant.py <model> <method> <tag> [node name to keep in float ...]
  model:  corner | ocr_det | ocr_rec
  method: minmax | percentile | entropy, optionally + "-s8" (signed activations) and/or "-conv"
          (only Conv/ConvTranspose/MatMul layers in int8; the rest stays float)
"""
import os, random, sys
import onnx
from onnx import version_converter
from PIL import Image
from onnxruntime.quantization import (CalibrationDataReader, CalibrationMethod, QuantFormat, QuantType,
                                      quantize_static)
from onnxruntime.quantization.shape_inference import quant_pre_process
import common as C

OUT = C.OUT
os.makedirs(OUT, exist_ok=True)


class Reader(CalibrationDataReader):
    def __init__(self, name, input_name):
        m = C.meta("calib"); d = os.path.join(C.DATA, "calib")
        feeds = []
        if name == "corner":
            for p in m["photos"]:
                img = Image.open(os.path.join(d, p["file"]))
                feeds.append(C.corner_input(img))
                feeds.append(C.corner_input(img.rotate(90, expand=True)))
        elif name == "ocr_det":
            for p in m["pages"]:
                img = Image.open(os.path.join(d, p["file"]))
                feeds.append(C.det_input(img, 960)[0])
                if len(feeds) % 4 == 0: feeds.append(C.det_input(img, 768)[0])
        else:
            rng = random.Random(5)
            for p in m["pages"][:25]:
                img = Image.open(os.path.join(d, p["file"]))
                for ln in rng.sample(p["lines"], min(10, len(p["lines"]))):
                    feeds.append(C.rec_input(img, ln["box"]))
                    if rng.random() < 0.2: feeds.append(C.rec_input(img, ln["box"], flip=True))
        print(name, "calibration inputs:", len(feeds))
        self.it = iter([{input_name: f} for f in feeds])

    def get_next(self):
        return next(self.it, None)


def drop_weight_inputs(model):
    """Older exports list every weight as a graph input too; keep only the real input."""
    inits = {i.name for i in model.graph.initializer}
    real = [i for i in model.graph.input if i.name not in inits]
    del model.graph.input[:]
    model.graph.input.extend(real)


def main():
    name, method, tag = sys.argv[1], sys.argv[2], sys.argv[3]
    conv_only = method.endswith("-conv"); method = method.removesuffix("-conv")
    signed = method.endswith("-s8"); method = method.removesuffix("-s8")
    keep_float = sys.argv[4:]
    src = os.path.join(C.ORIGINALS, f"{name}.onnx")
    pre = os.path.join(OUT, f"{name}_pre.onnx")
    if not os.path.exists(pre):
        model = onnx.load(src)
        drop_weight_inputs(model)
        # QDQ with per-channel weights needs opset 13. IR 3 files (the text reader) must also list
        # every constant as an input; a newer IR lets them stay plain constants.
        if model.opset_import[0].version < 13:
            model = version_converter.convert_version(model, 13)
        model.ir_version = max(model.ir_version, 8)
        tmp = os.path.join(OUT, f"{name}_op13.onnx")
        onnx.save(model, tmp)
        quant_pre_process(tmp, pre, skip_symbolic_shape=True)
        m2 = onnx.load(pre)
        drop_weight_inputs(m2)
        onnx.save(m2, pre)
    model = onnx.load(pre)
    excl = [n.name for n in model.graph.node if n.name in keep_float]
    if excl: print("not quantised:", excl)
    out = os.path.join(OUT, f"{name}_{tag}.onnx")
    quantize_static(
        pre, out, Reader(name, model.graph.input[0].name),
        quant_format=QuantFormat.QDQ, per_channel=True,
        activation_type=QuantType.QInt8 if signed else QuantType.QUInt8, weight_type=QuantType.QInt8,
        calibrate_method={"minmax": CalibrationMethod.MinMax, "percentile": CalibrationMethod.Percentile,
                          "entropy": CalibrationMethod.Entropy}[method],
        nodes_to_exclude=excl,
        op_types_to_quantize=["Conv", "ConvTranspose", "MatMul"] if conv_only else None,
        extra_options={"CalibMovingAverage": method == "minmax"},
    )
    print("wrote", out, os.path.getsize(out) // 1024, "KB")


if __name__ == "__main__":
    main()
