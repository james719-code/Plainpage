"""Synthetic, labelled test data for the three models.

photos: a page warped onto a background like a phone photo, with its true corners.
pages:  flattened pages (what OCR sees), with every text line's box and text.
lines:  text-line crops from those pages, with their text.

Two disjoint sets: 'calib' (for quantisation calibration) and 'eval' (for accuracy), made with
different seeds, texts and partly different fonts.
"""
import json, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

# Windows' standard fonts; elsewhere, point PLAINPAGE_FONTS at a folder with the same files.
FONTS = os.environ.get("PLAINPAGE_FONTS", "C:/Windows/Fonts").rstrip("/\\") + "/"
CALIB_FONTS = ["arial.ttf", "times.ttf", "calibri.ttf", "verdana.ttf", "cour.ttf"]
EVAL_FONTS = ["arial.ttf", "times.ttf", "georgia.ttf", "tahoma.ttf", "segoeui.ttf", "consola.ttf", "calibrib.ttf"]

EN = ("invoice receipt total amount due date payment paid balance customer account number reference "
      "description quantity price tax subtotal discount delivery address phone email order item service "
      "thank you for your business please pay within days office supplies paper toner chair desk lamp "
      "meeting notes agenda project report summary january february march april may june july august "
      "september october november december monday friday school letter certificate name signature").split()
FIL = ("salamat po resibo kabuuan bayad petsa pangalan tirahan halaga buwis presyo dami paglalarawan "
       "kostumer numero sanggunian paalala mangyaring magbayad loob araw kagamitan opisina papel upuan "
       "pulong ulat buod Enero Pebrero Marso Abril Mayo Hunyo Hulyo Agosto Setyembre Oktubre Nobyembre "
       "Disyembre paaralan liham sertipiko lagda niño señora piña Parañaque").split()


def words(rng, n):
    out = []
    for _ in range(n):
        r = rng.random()
        if r < 0.12: out.append(f"{rng.randint(1, 9999)}.{rng.randint(0, 99):02d}")
        elif r < 0.18: out.append(f"{rng.randint(1, 28)}/{rng.randint(1, 12)}/{rng.choice([2024, 2025, 2026])}")
        elif r < 0.22: out.append(rng.choice(["#", "No."]) + str(rng.randint(100, 99999)))
        elif r < 0.5: out.append(rng.choice(FIL))
        else: out.append(rng.choice(EN))
        if rng.random() < 0.08: out[-1] = out[-1].capitalize()
        if rng.random() < 0.05: out[-1] += rng.choice([",", ":", ";"])
    if rng.random() < 0.3: out[0] = out[0].upper()
    return " ".join(out)


def render_page(rng, fonts):
    W, H = 1240, 1754
    paper = tuple(int(255 - rng.random() * 18) for _ in range(3))
    img = Image.new("RGB", (W, H), paper)
    d = ImageDraw.Draw(img)
    lines = []
    y = rng.randint(60, 140)
    while y < H - 120:
        size = rng.choice([22, 26, 30, 34, 40, 52]) if rng.random() < 0.25 else rng.choice([18, 20, 22, 24, 28])
        font = ImageFont.truetype(FONTS + rng.choice(fonts), size)
        x = rng.randint(60, 220)
        text = words(rng, rng.randint(2, 9))
        color = (rng.randint(0, 60),) * 3 if rng.random() < 0.85 else (rng.randint(0, 160), rng.randint(0, 80), rng.randint(60, 200))
        bb = d.textbbox((x, y), text, font=font)
        if bb[2] > W - 50:
            y += size; continue
        d.text((x, y), text, font=font, fill=color)
        lines.append({"box": [bb[0], bb[1], bb[2], bb[3]], "text": text})
        if rng.random() < 0.06:  # a rule line, as in forms and tables
            d.line([(60, bb[3] + 10), (W - 60, bb[3] + 10)], fill=(90, 90, 90), width=2)
        y = bb[3] + int(size * rng.uniform(0.5, 1.6))
    return img, lines


def degrade(rng, img):
    """Camera-ish softness, an uneven shadow and sensor noise, like a flattened phone photo."""
    w, h = img.size
    a = np.asarray(img).astype(np.float32)
    gx, gy = np.meshgrid(np.linspace(0, 1, w), np.linspace(0, 1, h))
    shade = 1 - rng.uniform(0, 0.35) * np.clip(rng.uniform(-0.5, 1.5) * gx + rng.uniform(-0.5, 1.5) * gy - 0.3, 0, 1)
    a *= shade[..., None] * rng.uniform(0.8, 1.05)
    a += np.random.default_rng(rng.randint(0, 1 << 30)).normal(0, rng.uniform(1, 6), a.shape)
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    return img.filter(ImageFilter.GaussianBlur(rng.uniform(0.3, 1.3)))


def background(rng, w, h):
    kind = rng.random()
    if kind < 0.3:
        c = [rng.randint(20, 200) for _ in range(3)]
        a = np.full((h, w, 3), c, np.float32)
    elif kind < 0.6:  # wood-ish stripes
        base = np.array([rng.randint(80, 170), rng.randint(50, 110), rng.randint(20, 70)], np.float32)
        y = np.linspace(0, rng.uniform(20, 60), h)[:, None]
        stripes = np.sin(y + np.random.default_rng(rng.randint(0, 9999)).normal(0, 0.6, (h, w)).cumsum(1) * 0.02)
        a = base + 25 * stripes[..., None]
    else:  # cloth / desk noise
        n = np.random.default_rng(rng.randint(0, 9999)).normal(0, 1, (h // 8, w // 8, 3))
        n = np.asarray(Image.fromarray(((n - n.min()) / (np.ptp(n) + 1e-6) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC)).astype(np.float32)
        a = n * rng.uniform(0.2, 0.6) + rng.randint(30, 140)
    return a


def perspective_coeffs(dst, src):
    """PIL PERSPECTIVE coefficients mapping output points [dst] to input points [src]."""
    A, b = [], []
    for (x, y), (u, v) in zip(dst, src):
        A += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
        b += [u, v]
    return np.linalg.solve(np.array(A, float), np.array(b, float)).tolist()


def photo(rng, page):
    W, H = (1500, 2000) if rng.random() < 0.8 else (2000, 1500)
    bg = background(rng, W, H)
    pw, ph = page.size
    s = rng.uniform(0.55, 0.85) * min(W / pw, H / ph)
    cx, cy = W / 2 + rng.uniform(-0.08, 0.08) * W, H / 2 + rng.uniform(-0.08, 0.08) * H
    ang = np.radians(rng.uniform(-12, 12)) + (np.pi / 2 if W > H and rng.random() < 0.5 else 0)
    hw, hh = pw * s / 2, ph * s / 2
    quad = []
    for sx, sy in [(-1, -1), (1, -1), (1, 1), (-1, 1)]:
        x, y = sx * hw * rng.uniform(0.88, 1.0), sy * hh * rng.uniform(0.88, 1.0)
        quad.append((cx + x * np.cos(ang) - y * np.sin(ang), cy + x * np.sin(ang) + y * np.cos(ang)))
    coeffs = perspective_coeffs(quad, [(0, 0), (pw, 0), (pw, ph), (0, ph)])
    warped = page.transform((W, H), Image.PERSPECTIVE, coeffs, Image.BILINEAR, fillcolor=(0, 0, 0))
    mask = Image.new("L", page.size, 255).transform((W, H), Image.PERSPECTIVE, coeffs, Image.BILINEAR, fillcolor=0)
    m = np.asarray(mask).astype(np.float32)[..., None] / 255
    a = bg * (1 - m) + np.asarray(warped).astype(np.float32) * m
    gx, gy = np.meshgrid(np.linspace(0, 1, W), np.linspace(0, 1, H))
    a *= (1 - rng.uniform(0, 0.4) * np.clip(rng.uniform(-1, 1.5) * gx + rng.uniform(-1, 1.5) * gy - 0.2, 0, 1))[..., None]
    a += np.random.default_rng(rng.randint(0, 9999)).normal(0, rng.uniform(1, 5), a.shape)
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(rng.uniform(0.3, 1.5)))
    # The app's TL, TR, BR, BL is clockwise from the page's own top-left as it appears upright.
    truth = [[x / W, y / H] for x, y in quad]
    return img, truth


def make(name, seed, fonts, n_photos, n_pages, out):
    rng = random.Random(seed)
    d = os.path.join(out, name)
    os.makedirs(d, exist_ok=True)
    meta = {"photos": [], "pages": []}
    for i in range(n_photos):
        page, _ = render_page(rng, fonts)
        img, truth = photo(rng, page)
        f = f"photo_{i:03d}.jpg"
        img.save(os.path.join(d, f), quality=rng.randint(75, 95))
        meta["photos"].append({"file": f, "corners": truth})
    for i in range(n_pages):
        page, lines = render_page(rng, fonts)
        page = degrade(rng, page)
        f = f"page_{i:03d}.jpg"
        page.save(os.path.join(d, f), quality=rng.randint(80, 95))
        meta["pages"].append({"file": f, "lines": lines})
    json.dump(meta, open(os.path.join(d, "meta.json"), "w", encoding="utf-8"), ensure_ascii=False)
    print(name, len(meta["photos"]), "photos,", len(meta["pages"]), "pages,", sum(len(p["lines"]) for p in meta["pages"]), "lines")


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "data")
    make("calib", 1, CALIB_FONTS, 64, 40, out)
    make("eval", 777, EVAL_FONTS, 80, 40, out)
