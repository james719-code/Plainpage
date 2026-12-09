"""Model inputs and outputs prepared and read the way the app does (DocumentDetector, OcrEngine)."""
import json, math, os
import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(ROOT, "data")
ORIGINALS = os.path.join(ROOT, "originals")            # full-precision models (fetch_models.sh --originals)
OUT = os.path.join(ROOT, "out")                        # quantised models (quant.py)
ASSETS = os.path.normpath(os.path.join(ROOT, "..", "..", "app", "src", "main", "assets", "models"))
INVOICE = os.path.normpath(os.path.join(ROOT, "..", "..", "app", "src", "androidTest", "assets", "invoice_photo.jpg"))
DICT = open(os.path.join(ASSETS, "latin_dict.txt"), encoding="utf-8").read().split("\n")
if DICT and DICT[-1] == "": DICT = DICT[:-1]


def meta(name):
    return json.load(open(os.path.join(DATA, name, "meta.json"), encoding="utf-8"))


def smooth_scale(img, w, h):
    """ImageIO.smoothScale: halve while possible, then one bilinear step."""
    while img.width // 2 >= w and img.height // 2 >= h:
        img = img.resize((img.width // 2, img.height // 2), Image.BILINEAR)
    return img if img.size == (w, h) else img.resize((w, h), Image.BILINEAR)


# ---- corner model -------------------------------------------------------------------------
def corner_input(img):
    a = np.asarray(smooth_scale(img.convert("RGB"), 256, 256)).astype(np.float32) / 255
    return a.transpose(2, 0, 1)[None]


def corner_points(heat, thr=0.2):
    """Per map, the brightest blob's weighted centre (HeatmapCorners.candidates, top candidate)."""
    size = heat.shape[-1]
    pts = []
    for c in range(4):
        m = heat[0, c]
        lab, n = ndimage.label(m > thr)
        if n == 0: pts.append(None); continue
        peaks = ndimage.maximum(m, lab, range(1, n + 1))
        k = int(np.argmax(peaks)) + 1
        ys, xs = np.nonzero(lab == k)
        w = m[ys, xs]
        pts.append(((np.sum((xs + 0.5) * w) / w.sum()) / size, (np.sum((ys + 0.5) * w) / w.sum()) / size))
    return pts


def corner_error(pred, truth):
    """Largest corner distance (normalised), best over the 4 cyclic labellings; inf if a corner is missing."""
    if any(p is None for p in pred) or any(p is None for p in truth): return math.inf
    best = math.inf
    for s in range(4):
        e = max(math.dist(pred[(i + s) % 4], truth[i]) for i in range(4))
        best = min(best, e)
    return best


# ---- text detector ------------------------------------------------------------------------
def det_input(img, max_side=960):
    w0, h0 = img.size
    s = min(1, max_side / max(w0, h0))
    w = max(32, round(w0 * s / 32) * 32); h = max(32, round(h0 * s / 32) * 32)
    a = np.asarray(smooth_scale(img.convert("RGB"), w, h)).astype(np.float32) / 255
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    x = np.stack([(b - 0.485) / 0.229, (g - 0.456) / 0.224, (r - 0.406) / 0.225])[None].astype(np.float32)
    return x, w0 / w, h0 / h


def db_boxes(prob, sx, sy, thresh=0.3, box_thresh=0.6, unclip=1.6):
    """DbPostProcess.boxes, upright boxes in page pixels."""
    p = prob[0, 0]
    h, w = p.shape
    lab, n = ndimage.label(p > thresh)
    out = []
    for i, sl in enumerate(ndimage.find_objects(lab), 1):
        if sl is None: continue
        ys, xs = sl
        bw, bh = xs.stop - xs.start, ys.stop - ys.start
        if bw < 2 or bh < 2 or bw * bh < 8: continue
        mask = lab[sl] == i
        if p[sl][mask].mean() < box_thresh: continue
        d = bw * bh * unclip / (2 * (bw + bh))
        out.append([max(0, xs.start - d) * sx, max(0, ys.start - d) * sy, min(w, xs.stop + d) * sx, min(h, ys.stop + d) * sy])
    return out


def iou(a, b):
    ix = max(0, min(a[2], b[2]) - max(a[0], b[0])); iy = max(0, min(a[3], b[3]) - max(a[1], b[1]))
    inter = ix * iy
    return inter / ((a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - inter + 1e-9)


# ---- text recogniser ----------------------------------------------------------------------
def rec_input(page, box, flip=False):
    l, t, r, b = box
    pad = 0.15 * (b - t)
    crop = page.convert("RGB").crop((int(l - pad), int(t - pad), math.ceil(r + pad), math.ceil(b + pad)))
    if flip: crop = crop.rotate(180)
    w = min(1600, max(16, math.ceil(48 * crop.width / crop.height)))
    a = np.asarray(crop.resize((w, 48), Image.BILINEAR)).astype(np.float32) / 127.5 - 1
    return a[..., ::-1].transpose(2, 0, 1)[None].copy()  # BGR


def ctc(probs):
    """CtcDecoder.decode: greedy, blank 0, class n+1 is a space."""
    idx = probs[0].argmax(-1); conf = probs[0].max(-1)
    s, cs, prev = [], [], -1
    for i, c in zip(idx, conf):
        if i != 0 and i != prev:
            s.append(DICT[i - 1] if i - 1 < len(DICT) else " "); cs.append(c)
        prev = i
    return "".join(s).strip(), float(np.mean(cs)) if cs else 0.0


def cer(a, b):
    """Character error rate of [a] against the truth [b] (Levenshtein / len(b))."""
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i] + [0] * len(b)
        for j, cb in enumerate(b, 1):
            cur[j] = min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb))
        prev = cur
    return prev[-1] / max(1, len(b))
