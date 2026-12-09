"""Accuracy of model variants on the 'eval' set (and the app's test invoice), against the truth.

usage: evaluate.py <model> <variant path or 'fp32'> ...
"""
import math, os, sys
import numpy as np
import onnxruntime as ort
from PIL import Image
import common as C

INVOICE = C.INVOICE
INVOICE_TRUTH = [[0.1533, 0.13], [0.86, 0.165], [0.9067, 0.9], [0.1067, 0.86]]


def session(name, variant):
    path = os.path.join(C.ORIGINALS, f"{name}.onnx") if variant == "fp32" else variant
    o = ort.SessionOptions(); o.intra_op_num_threads = 4
    o.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
    return ort.InferenceSession(path, o, providers=["CPUExecutionProvider"])


def run(s, x):
    return s.run(None, {s.get_inputs()[0].name: x})[0]


def eval_corner(s):
    m = C.meta("eval"); d = os.path.join(C.DATA, "eval")
    errs, pts = [], []
    for p in m["photos"]:
        pred = C.corner_points(run(s, C.corner_input(Image.open(os.path.join(d, p["file"])))))
        errs.append(C.corner_error(pred, p["corners"])); pts.append(pred)
    inv = C.corner_points(run(s, C.corner_input(Image.open(INVOICE))))
    e = np.array(errs)
    ok = e[np.isfinite(e)]
    return {"median err": float(np.median(ok)), "p90 err": float(np.percentile(ok, 90)),
            "within 0.03": f"{int((e < 0.03).sum())}/{len(e)}", "missing corner": int((~np.isfinite(e)).sum()),
            "invoice err": C.corner_error(inv, INVOICE_TRUTH)}, pts


def eval_det(s, side=960):
    m = C.meta("eval"); d = os.path.join(C.DATA, "eval")
    tp = fp = fn = 0
    for p in m["pages"]:
        x, sx, sy = C.det_input(Image.open(os.path.join(d, p["file"])), side)
        boxes = C.db_boxes(run(s, x), sx, sy)
        truth = [ln["box"] for ln in p["lines"]]
        used = set()
        for b in boxes:
            j = max(range(len(truth)), key=lambda k: C.iou(b, truth[k]), default=None)
            if j is not None and j not in used and C.iou(b, truth[j]) >= 0.5: tp += 1; used.add(j)
            else: fp += 1
        fn += len(truth) - len(used)
    pr, rc = tp / max(1, tp + fp), tp / max(1, tp + fn)
    return {f"recall@{side}": round(rc, 4), f"precision@{side}": round(pr, 4), f"F1@{side}": round(2 * pr * rc / max(1e-9, pr + rc), 4)}


def eval_rec(s):
    m = C.meta("eval"); d = os.path.join(C.DATA, "eval")
    cers, exact, outs, conf, fconf = [], 0, [], [], []
    for p in m["pages"]:
        img = Image.open(os.path.join(d, p["file"]))
        for i, ln in enumerate(p["lines"]):
            text, c = C.ctc(run(s, C.rec_input(img, ln["box"])))
            cers.append(C.cer(text, ln["text"])); exact += text == ln["text"]; outs.append(text); conf.append(c)
            if i % 4 == 0: fconf.append(C.ctc(run(s, C.rec_input(img, ln["box"], flip=True)))[1])
    return {"CER %": round(100 * float(np.mean(cers)), 3), "exact lines": f"{exact}/{len(cers)}",
            "mean conf": round(float(np.mean(conf)), 4), "upside-down conf": round(float(np.mean(fconf)), 4),
            "upright gap": round(float(np.mean(conf) - np.mean(fconf)), 4)}, outs


def eval_page_ocr(det, rec, side=960):
    """Whole-page OCR as the app runs it: detect lines, read each box. Word recall/precision vs truth."""
    from collections import Counter
    m = C.meta("eval"); d = os.path.join(C.DATA, "eval")
    hit = want = got = 0
    for p in m["pages"]:
        img = Image.open(os.path.join(d, p["file"]))
        x, sx, sy = C.det_input(img, side)
        boxes = C.db_boxes(run(det, x), sx, sy)
        words = Counter()
        for b in boxes:
            t, c = C.ctc(run(rec, C.rec_input(img, b)))
            if t and c >= 0.5: words.update(t.split())
        truth = Counter(w for ln in p["lines"] for w in ln["text"].split())
        hit += sum((words & truth).values()); want += sum(truth.values()); got += sum(words.values())
    return {"word recall": round(hit / want, 4), "word precision": round(hit / max(1, got), 4)}


def main():
    if sys.argv[1] == "page":  # page <det variant> <rec variant>
        det, rec = session("ocr_det", sys.argv[2]), session("ocr_rec", sys.argv[3])
        r = {**eval_page_ocr(det, rec, 960), **{k + "@768": v for k, v in eval_page_ocr(det, rec, 768).items()}}
        print(f"page     det={os.path.basename(sys.argv[2])} rec={os.path.basename(sys.argv[3])}", r, flush=True)
        return
    name = sys.argv[1]
    base_out = None
    for v in sys.argv[2:]:
        s = session(name, v)
        label = os.path.basename(v)
        if name == "corner":
            r, out = eval_corner(s)
            if base_out is None: base_out = out
            else:
                diffs = [C.corner_error(a, b) for a, b in zip(out, base_out)]
                r["vs fp32 median"] = float(np.median([x for x in diffs if math.isfinite(x)]))
                r["vs fp32 max"] = float(max(diffs))
        elif name == "ocr_det":
            r = {**eval_det(s, 960), **eval_det(s, 768)}
        else:
            r, out = eval_rec(s)
            if base_out is None: base_out = out
            else: r["same text as fp32"] = f"{sum(a == b for a, b in zip(out, base_out))}/{len(out)}"
        print(f"{name:8s} {label:28s}", {k: (round(x, 4) if isinstance(x, float) else x) for k, x in r.items()}, flush=True)


if __name__ == "__main__":
    main()
