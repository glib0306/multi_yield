"""Builds the result charts (SVG) for the thesis and the paper from docs/research/data/*.tsv.

Plain SVG, no plotting library. Colours: categorical slots 1-3 of the reference palette (blue, orange, aqua),
a single-hue blue ramp for the heat maps, neutral inks for all text.
"""
import os
import statistics as st
from collections import defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, 'data')
FIGS = os.path.join(HERE, 'figs')

S1, S2, S3 = '#257de0', '#f47230', '#00b894'
INK, INK2, GRID, AXIS = '#191919', '#5c5c5c', '#e6e6e6', '#9a9a9a'
FONT = "font-family:'Segoe UI',Arial,sans-serif"
RAMP = ['#eef5fd', '#cfe3fa', '#a6cbf4', '#74aced', '#448ce3', '#2470c7', '#1b55a0', '#143e77']


def rows(name):
    with open(os.path.join(DATA, name), encoding='utf-8') as f:
        return [l.rstrip('\n').split('\t') for l in f if l.strip()]


def esc(s):
    return str(s).replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')


class Chart:
    """Single-axis XY chart with recessive grid, thin marks and direct labels."""

    def __init__(self, w=560, h=300, l=58, r=110, t=16, b=46):
        self.w, self.h, self.l, self.r, self.t, self.b = w, h, l, r, t, b
        self.parts = []

    def scale(self, x0, x1, y0, y1):
        self.x0, self.x1, self.y0, self.y1 = x0, x1, y0, y1

    def X(self, v):
        return self.l + (v - self.x0) / (self.x1 - self.x0) * (self.w - self.l - self.r)

    def Y(self, v):
        return self.h - self.b - (v - self.y0) / (self.y1 - self.y0) * (self.h - self.t - self.b)

    def axes(self, xticks, yticks, xlabel, ylabel, xfmt=str, yfmt=str):
        p = self.parts
        for v in yticks:
            y = self.Y(v)
            p.append(f'<line x1="{self.l}" x2="{self.w - self.r}" y1="{y:.1f}" y2="{y:.1f}" stroke="{GRID}" stroke-width="1"/>')
            p.append(f'<text x="{self.l - 8}" y="{y + 4:.1f}" text-anchor="end" font-size="11" fill="{INK2}">{esc(yfmt(v))}</text>')
        base = self.Y(max(self.y0, min(0, self.y1))) if self.y0 < 0 < self.y1 else self.h - self.b
        p.append(f'<line x1="{self.l}" x2="{self.w - self.r}" y1="{base:.1f}" y2="{base:.1f}" stroke="{AXIS}" stroke-width="1"/>')
        for v in xticks:
            x = self.X(v)
            p.append(f'<line x1="{x:.1f}" x2="{x:.1f}" y1="{self.h - self.b}" y2="{self.h - self.b + 4}" stroke="{AXIS}"/>')
            p.append(f'<text x="{x:.1f}" y="{self.h - self.b + 17}" text-anchor="middle" font-size="11" fill="{INK2}">{esc(xfmt(v))}</text>')
        p.append(f'<text x="{(self.l + self.w - self.r) / 2:.1f}" y="{self.h - 8}" text-anchor="middle" font-size="12" fill="{INK}">{esc(xlabel)}</text>')
        p.append(f'<text transform="translate(14 {(self.t + self.h - self.b) / 2:.1f}) rotate(-90)" text-anchor="middle" font-size="12" fill="{INK}">{esc(ylabel)}</text>')

    def line(self, pts, color, label=None, dots=True, dash=None):
        d = ' '.join(f'{"M" if i == 0 else "L"}{self.X(x):.1f},{self.Y(y):.1f}' for i, (x, y) in enumerate(pts))
        da = f' stroke-dasharray="{dash}"' if dash else ''
        self.parts.append(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="2" stroke-linejoin="round"{da}/>')
        if dots:
            for x, y in pts:
                self.parts.append(f'<circle cx="{self.X(x):.1f}" cy="{self.Y(y):.1f}" r="4" fill="{color}" stroke="#fff" stroke-width="2"/>')
        if label:
            x, y = pts[-1]
            self.parts.append(f'<text x="{self.X(x) + 9:.1f}" y="{self.Y(y) + 4:.1f}" font-size="11.5" fill="{INK}">{esc(label)}</text>')

    def label(self, x, y, text, anchor='start', dy=0, size=11, color=INK2, dx=0):
        self.parts.append(f'<text x="{self.X(x) + dx:.1f}" y="{self.Y(y) + dy:.1f}" text-anchor="{anchor}" font-size="{size}" fill="{color}">{esc(text)}</text>')

    def raw(self, s):
        self.parts.append(s)

    def svg(self):
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {self.w} {self.h}" width="{self.w}" height="{self.h}" '
                f'style="{FONT}">' + ''.join(self.parts) + '</svg>')


def save(name, svg):
    with open(os.path.join(FIGS, name), 'w', encoding='utf-8') as f:
        f.write(svg)


def legend(c, items, x, y):
    for i, (color, text) in enumerate(items):
        yy = y + i * 18
        c.raw(f'<line x1="{x}" x2="{x + 18}" y1="{yy}" y2="{yy}" stroke="{color}" stroke-width="2"/>'
              f'<circle cx="{x + 9}" cy="{yy}" r="4" fill="{color}" stroke="#fff" stroke-width="2"/>'
              f'<text x="{x + 24}" y="{yy + 4}" font-size="11" fill="{INK}">{esc(text)}</text>')


# ---------------------------------------------------------------- irrigation
def irrigation():
    r = rows('r_irrigation.tsv')
    kc = [(float(x[2]), float(x[3]), x[4]) for x in r if x[0] == 'kccurve']
    c = Chart(r=40)
    c.scale(0, 1, 0, 1.4)
    c.axes([0, .2, .4, .6, .8, 1], [0, .2, .4, .6, .8, 1, 1.2, 1.4], 'Fraction of the season (days after planting / 120)', 'Crop coefficient Kc',
           xfmt=lambda v: f'{v:.1f}', yfmt=lambda v: f'{v:.1f}')
    c.line([(f, k) for f, k, _ in kc], S1, dots=True)
    for f, lab in [(0.075, 'initial'), (0.55, 'mid-season'), (0.9, 'late')]:
        c.label(f, 1.3, lab, anchor='middle', color=INK2)
    for f in (0.15, 0.35, 0.75):
        c.raw(f'<line x1="{c.X(f):.1f}" x2="{c.X(f):.1f}" y1="{c.t}" y2="{c.h - c.b}" stroke="{AXIS}" stroke-dasharray="3 3"/>')
    save('kc_curve.svg', c.svg())

    lat = [(int(x[1]), float(x[2])) for x in r if x[0] == 'latitude']
    c = Chart(r=40)
    c.scale(-45, 60, 0, 7)
    c.axes([-45, -30, -15, 0, 15, 30, 45, 60], [0, 1, 2, 3, 4, 5, 6, 7], 'Latitude (degrees, negative = south)', 'Mean ET0 (mm/day)',
           xfmt=lambda v: f'{v}', yfmt=lambda v: f'{v}')
    c.line(lat, S1)
    c.label(-44, 0.6, 'Same 7-day temperature record, 11-17 December', color=INK2)
    save('et0_latitude.svg', c.svg())

    comp = [x for x in r if x[0] == 'completeness']
    days = [7, 5, 3, 1, 0]
    c = Chart(r=30, t=44)
    c.scale(-0.6, 4.6, 0, 70)
    c.axes(range(5), [0, 10, 20, 30, 40, 50, 60, 70], 'Days of temperature data in the last 7 days', 'Stated uncertainty (%)',
           xfmt=lambda i: str(days[int(i)]), yfmt=lambda v: f'{v}')
    for soil, color, off in ((1, S1, -0.17), (0, S2, 0.17)):
        for i, d in enumerate(days):
            v = [float(x[6]) for x in comp if int(x[1]) == d and int(x[2]) == soil][0]
            x = c.X(i + off) - 12
            y = c.Y(v)
            c.raw(f'<path d="M{x:.1f},{c.h - c.b} L{x:.1f},{y + 4:.1f} Q{x:.1f},{y:.1f} {x + 4:.1f},{y:.1f} L{x + 20:.1f},{y:.1f} Q{x + 24:.1f},{y:.1f} {x + 24:.1f},{y + 4:.1f} L{x + 24:.1f},{c.h - c.b} Z" fill="{color}"/>')
            c.raw(f'<text x="{x + 12:.1f}" y="{y - 5:.1f}" text-anchor="middle" font-size="10" fill="{INK2}">{v:.0f}</text>')
    c.raw(f'<rect x="{c.l}" y="6" width="12" height="12" rx="2" fill="{S1}"/><text x="{c.l + 18}" y="16" font-size="11" fill="{INK}">soil sensor, known latitude</text>')
    c.raw(f'<rect x="{c.l + 200}" y="6" width="12" height="12" rx="2" fill="{S2}"/><text x="{c.l + 218}" y="16" font-size="11" fill="{INK}">no soil sensor, latitude assumed</text>')
    save('completeness.svg', c.svg())


# ---------------------------------------------------------------- pest risk heat maps
def pest():
    r = [x for x in rows('r_pest.tsv') if x[0] == 'pestgrid']
    temps = sorted({int(x[1]) for x in r})
    rhs = sorted({int(x[2]) for x in r})
    names = ['Brown planthopper', 'Rice blast', 'Sheath blight']
    cw, ch, gap, left, top = 15, 17, 36, 44, 24
    pw = len(temps) * cw
    W = left + 3 * pw + 2 * gap + 120
    H = top + len(rhs) * ch + 52
    parts = []
    for k, name in enumerate(names):
        ox = left + k * (pw + gap)
        parts.append(f'<text x="{ox + pw / 2}" y="14" text-anchor="middle" font-size="12" fill="{INK}">{name}</text>')
        for x in r:
            i, j = temps.index(int(x[1])), rhs.index(int(x[2]))
            v = float(x[3 + k])
            col = RAMP[min(7, int(v * 8 - 1e-9))] if v > 0 else RAMP[0]
            parts.append(f'<rect x="{ox + i * cw + 1}" y="{top + (len(rhs) - 1 - j) * ch + 1}" width="{cw - 2}" height="{ch - 2}" rx="2" fill="{col}"/>')
        for i, t in enumerate(temps):
            if t % 4 == 0:
                parts.append(f'<text x="{ox + i * cw + cw / 2}" y="{top + len(rhs) * ch + 14}" text-anchor="middle" font-size="10" fill="{INK2}">{t}</text>')
        parts.append(f'<text x="{ox + pw / 2}" y="{top + len(rhs) * ch + 32}" text-anchor="middle" font-size="11" fill="{INK}">Temperature (C)</text>')
        if k == 0:
            for j, h in enumerate(rhs):
                parts.append(f'<text x="{ox - 6}" y="{top + (len(rhs) - 1 - j) * ch + ch / 2 + 4}" text-anchor="end" font-size="10" fill="{INK2}">{h}%</text>')
    lx = left + 3 * pw + 2 * gap + 18
    parts.append(f'<text x="{lx}" y="{top + 4}" font-size="11" fill="{INK}">Risk score</text>')
    for i, col in enumerate(RAMP):
        parts.append(f'<rect x="{lx}" y="{top + 12 + (7 - i) * 16}" width="16" height="14" rx="2" fill="{col}"/>')
        parts.append(f'<text x="{lx + 22}" y="{top + 23 + (7 - i) * 16}" font-size="10" fill="{INK2}">{i / 8:.2f}-{(i + 1) / 8:.2f}</text>')
    parts.append(f'<text x="{lx}" y="{top + 12 + 8 * 16 + 14}" font-size="10" fill="{INK2}">High from 0.66</text>')
    parts.append(f'<text transform="translate(10 {top + len(rhs) * ch / 2}) rotate(-90)" text-anchor="middle" font-size="11" fill="{INK}">Relative humidity</text>')
    save('pest_grid.svg', f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" style="{FONT}">' + ''.join(parts) + '</svg>')


# ---------------------------------------------------------------- image measurement
def image():
    r = rows('r_image.tsv')
    cov = [x for x in r if x[0] == 'cover']
    lights = [0.6, 0.8, 1.0, 1.2]
    c = Chart(r=150)
    c.scale(0.55, 1.25, -2, 0.5)
    c.axes(lights, [-2, -1.5, -1, -0.5, 0, 0.5], 'Illumination factor (1.0 = reference exposure)', 'Cover error (percentage points)',
           xfmt=lambda v: f'{v:.1f}', yfmt=lambda v: f'{v:+.1f}' if v else '0')
    for var, color, lab in (('uniform', S1, 'uniform leaves'), ('hard', S2, 'mixed tones, shadow, glare')):
        pts, lo, hi = [], [], []
        for L in lights:
            e = [float(x[7]) - float(x[6]) for x in cov if x[1] == var and abs(float(x[3]) - L) < 1e-6]
            pts.append((L, st.mean(e)))
            lo.append(min(e))
            hi.append(max(e))
        for (L, _), a, b in zip(pts, lo, hi):
            c.raw(f'<line x1="{c.X(L):.1f}" x2="{c.X(L):.1f}" y1="{c.Y(a):.1f}" y2="{c.Y(b):.1f}" stroke="{color}" stroke-width="1.5" opacity="0.6"/>')
        c.line(pts, color, label=lab)
    c.label(0.56, -1.9, 'Points: mean of 36 images; bars: min-max', color=INK2, size=10)
    save('cover_error.svg', c.svg())

    # index stability: each index relative to its value at light = 1.0 (uniform canopy, brown soil)
    def rel(col, L):
        sel = lambda LL: [float(x[col]) for x in cov if x[1] == 'uniform' and x[2] == 'brown' and abs(float(x[3]) - LL) < 1e-6]
        return st.mean(sel(L)) / st.mean(sel(1.0))
    c = Chart(r=150)
    c.scale(0.55, 1.25, 0.85, 1.15)
    c.axes(lights, [0.85, 0.9, 0.95, 1.0, 1.05, 1.1, 1.15], 'Illumination factor', 'Index relative to value at 1.0',
           xfmt=lambda v: f'{v:.1f}', yfmt=lambda v: f'{v:.2f}')
    spread = max(abs(rel(col, L) - 1) for col in (10, 11, 12) for L in lights)
    c.line([(L, rel(10, L)) for L in lights], S1, label='g, ExG, VARI')
    c.line([(L, rel(13, L)) for L in lights], S2, label='DGCI')
    c.label(0.56, 0.86, f'g, ExG and VARI coincide (largest change {100 * spread:.1f}%)', color=INK2, size=10)
    save('index_light.svg', c.svg())

    g = [x for x in r if x[0] == 'grains']
    counts = [25, 50, 100, 150, 200, 300]
    c = Chart(r=150)
    c.scale(0, 320, -14, 2)
    c.axes([0, 50, 100, 150, 200, 250, 300], [-14, -12, -10, -8, -6, -4, -2, 0, 2], 'True number of grains in the image', 'Count error (%)',
           yfmt=lambda v: f'{v:+d}' if v else '0')
    for sc, color, lab in (('1.0000', S1, '400 x 400 px'), ('2.5000', S2, '1000 x 1000 px')):
        pts = []
        for n in counts:
            e = [100 * (int(x[6]) - n) / n for x in g if x[1] == sc and int(x[3]) == n]
            pts.append((n, st.mean(e)))
        c.line(pts, color, label=lab)
    c.label(5, -13, 'Mean of 5 images per point; grains may overlap', color=INK2, size=10)
    save('grain_error.svg', c.svg())


# ---------------------------------------------------------------- QR and area
def qr_area():
    d = [x for x in rows('r_qr.tsv') if x[0] == 'qrtime']
    a = [x for x in rows('r_qr_android.tsv') if x[0] == 'qrtime']
    c = Chart(r=150)
    c.scale(0, 2400, 0, 25)
    c.axes([0, 400, 800, 1200, 1600, 2000, 2400], [0, 5, 10, 15, 20, 25], 'Payload (bytes)', 'Time per operation (ms)')
    c.line([(int(x[1]), float(x[4])) for x in d], S1)
    c.line([(int(x[1]), float(x[5])) for x in d], S1, label=None, dash='5 4')
    c.line([(int(x[1]), float(x[4])) for x in a], S2)
    hi_d, hi_a = float(d[-1][4]), float(a[-1][4])
    c.label(2300, hi_d, 'encode, JVM', dy=(-6 if hi_d >= hi_a else 14), color=INK, dx=9)
    c.label(2300, hi_a, 'encode, ART', dy=(14 if hi_d >= hi_a else -6), color=INK, dx=9)
    c.line([(int(x[1]), float(x[5])) for x in a], S2, label=None, dash='5 4')
    c.label(2300, float(d[-1][5]), 'decode, JVM', dy=4, color=INK, dx=9)
    c.label(2300, float(a[-1][5]), 'decode, ART', dy=4, color=INK, dx=9)
    save('qr_time.svg', c.svg())

    r = [x for x in rows('r_area.tsv')]
    by = defaultdict(list)
    for x in r:
        by[int(x[1])].append(float(x[6]))
    c = Chart(r=40)
    c.scale(-5, 65, -0.7, 0.6)
    c.axes([0, 15, 30, 45, 60], [-0.6, -0.4, -0.2, 0, 0.2, 0.4, 0.6], 'Latitude of the field (degrees)', 'Area error vs WGS 84 geodesic (%)',
           yfmt=lambda v: f'{v:+.1f}' if abs(v) > 1e-9 else '0')
    c.line([(k, st.mean(v)) for k, v in sorted(by.items())], S1)
    for k, v in sorted(by.items()):
        c.label(k, st.mean(v), f'{st.mean(v):+.2f}%', anchor='middle', dy=-10 if st.mean(v) > 0 else 18, color=INK)
    c.label(-4, -0.62, '20 polygons per latitude, 0.09 ha to 14 km2; spread across sizes at most 0.001 points', color=INK2, size=10)
    save('area_error.svg', c.svg())


if __name__ == '__main__':
    os.makedirs(FIGS, exist_ok=True)
    irrigation()
    pest()
    image()
    qr_area()
    print('charts written to', FIGS)
