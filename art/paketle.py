"""Render karelerini uygulama varliklarina cevirir: python paketle.py <render klasoru>"""
import glob, os, sys
from PIL import Image
K = sys.argv[1]; A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets')
W, H, SUTUN, KARE = 416, 480, 7, 21
eksik = []
for s in sorted(glob.glob(K + '/*.png')):
    i = os.path.basename(s)[:-4]
    if i.startswith('zincir_'):
        Image.open(s).resize((72, 96), Image.LANCZOS).save(f'{A}/zincir/{i[7:]}.webp', quality=92, method=6); continue
    if i[-3:-2] == '_' and i[-2:].isdigit(): continue
    k = [f'{K}/{i}_{n:02d}.png' for n in range(KARE)]
    if not all(map(os.path.exists, k)): eksik.append(i); continue
    t = Image.new('RGBA', (W * SUTUN, H * (KARE // SUTUN)))
    for n, p in enumerate(k): t.paste(Image.open(p), (n % SUTUN * W, n // SUTUN * H))
    t.save(f'{A}/kolye/{i}.webp', quality=88, alpha_quality=95, method=4)
    Image.open(s).save(f'{A}/buyuk/{i}.webp', quality=90, alpha_quality=95, method=4); print('OK', i)
print('EKSIK', eksik)
