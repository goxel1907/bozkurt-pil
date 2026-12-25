"""Kaynak fotografi madalyon dokusuna, imza SVG'sini kontura cevirir."""
import json, re
import numpy as np
from PIL import Image, ImageFilter
from svgpathtools import parse_path
im = Image.open('src/ataturk_1930s_PD.jpg').convert('L')
# Yuz degistirilmez: yalniz kadraj, ustte zemin payi, kenar kararmasi ve sicak tek renk tonlama.
pay = 72; a = np.asarray(im).astype(float)
ust = np.asarray(im.filter(ImageFilter.GaussianBlur(14))).astype(float)[14:15].repeat(pay, 0)
a = np.vstack([ust, a[14:]]); x, y, k = 122, 8, 490
im = Image.fromarray(a.clip(0, 255).astype('uint8')).crop((x, y, x + k, y + k)).resize((1024, 1024), Image.LANCZOS)
v = np.asarray(im).astype(float) / 255
yy, xx = np.mgrid[-1:1:1024j, -1:1:1024j]; v = v * (1 - .45 * np.clip((np.hypot(xx, yy) - .72) / .28, 0, 1) ** 2)
r = [0, .25, .6, 1]; t = np.array([[20, 12, 8], [92, 62, 38], [205, 168, 118], [255, 244, 222]])
Image.fromarray(np.stack([np.interp(v, r, t[:, i]) for i in range(3)], -1).astype('uint8')).save('src/ataturk.png')
d = re.search(r'\sd="([^"]+)"', open('src/imza_PD.svg').read()).group(1); out = []
for s in parse_path(d).continuous_subpaths():
    if s.length() < 1: continue
    n = max(12, int(s.length() / 1.6)); p = [s.point(q) for q in np.linspace(0, 1, n, endpoint=False)]
    out.append([(round(z.real, 2), round(z.imag, 2)) for z in p])
print(len(out), sum(map(len, out))); json.dump(out, open('src/imza.json', 'w'))
