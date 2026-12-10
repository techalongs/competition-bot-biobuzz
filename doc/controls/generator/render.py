#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.13"
# dependencies = [
#     "fonttools==4.69.1",
#     "brotli==1.2.1",
# ]
# ///
"""Draws the gamepad cheat sheet from doc/controls/cheatsheet.json.

    doc/controls/generator/render.py           # check, write the text version and
                                               # the HTML, and if the HTML changed,
                                               # the PDF and page PNGs
    doc/controls/generator/render.py --check   # only check cheatsheet.json
    doc/controls/generator/render.py --force   # redo the PDF and PNGs anyway

uv installs the packages listed above on the first run. update.py imports this file, so
keep the same versions in its list.

The text version (controls.md) is written next to cheatsheet.json and is kept in git. The
drawn files go to doc/controls/out, which git ignores: the GitHub workflow uploads the PDFs
and PNGs to a public URL instead (see README.md). They are:

    controls.pdf, controls-1.png, controls-2.png    one page per gamepad, with descriptions
    controls-combined.pdf, controls-combined.png    one page, both gamepads on one controller
                                                    (gamepad 1 in blue, gamepad 2 in red)
    controls.html, controls-combined.html           what the PDFs are made from

The one-page sheet is drawn from the same cheatsheet.json and needs no wording of its own.

Each page is one SVG in 1/100-inch units (1100 x 850 = US Letter landscape), so the
screen view and the printed page match. The layout is automatic: every button the JSON
lists gets a callout in the left column, the right column or the band above the
controller, stacked as close to its button as space allows, with a leader line routed
around the other buttons. If anything doesn't fit (a line too long, a column too full,
no clear path for a line) the problems are printed, nothing is written, and the exit
status is 1, so a broken sheet never replaces a good one.

The PDF needs Google Chrome or Chromium (set CHROME to its path if it isn't found);
the PNGs need pdftoppm, and the checks pdfinfo and pdffonts, all from poppler.
"""
import argparse
import datetime as dt
import html
import json
import math
import os
import shutil
import subprocess
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path

from fontTools.ttLib import TTFont

HERE = Path(__file__).resolve().parent
CONTROLS_DIR = HERE.parent
FONT_DIR = CONTROLS_DIR / 'fonts'
CONTENT_FILE = CONTROLS_DIR / 'cheatsheet.json'
OUT_DIR = CONTROLS_DIR / 'out'       # drawn files; not in git (see .gitignore)
HTML_NAME = 'controls.html'
PDF_NAME = 'controls.pdf'
PNG_NAMES = ('controls-1.png', 'controls-2.png')   # page 1: gamepad 1, page 2: gamepad 2
TEXT_NAME = 'controls.md'
# The one-page sheet: both gamepads on a single controller.
COMBINED_HTML_NAME = 'controls-combined.html'
COMBINED_PDF_NAME = 'controls-combined.pdf'
COMBINED_PNG_NAME = 'controls-combined.png'
SOURCE_NAME = 'TwoController.java'

# Palette
INK = '#2B2118'        # propolis brown-black: all text and outlines
INK_SOFT = '#6A5D4F'   # secondary text
HONEY = '#F2A81D'      # a button that does something
WAX = '#EEE8DD'        # a button that does nothing
WAX_LINE = '#C4B9A8'
WAX_MARK = '#ADA291'
PANEL = '#FAF6EE'
PAPER = '#FFFFFF'

# ---------------------------------------------------------------- text measuring
FONTS = {  # css class -> (font file, size)
    'k-num': ('barlow-condensed-700', 62),
    'k-role': ('barlow-condensed-700', 60),
    'k-sub': ('barlow-500', 19),
    'k-conn-b': ('barlow-600', 17),
    'k-conn': ('barlow-400', 17),
    'k-title': ('barlow-condensed-700', 26),
    'k-chip': ('barlow-condensed-600', 16),
    'k-desc': ('barlow-400', 17.5),
    'k-tag': ('barlow-600', 13),
    'k-head': ('barlow-condensed-700', 21),
    'k-note': ('barlow-400', 16),
    'k-legend': ('barlow-400', 16),
    'k-pad': ('barlow-condensed-700', 14),
    'k-src': ('barlow-400', 13),
    # combined page only
    'k-num2': ('barlow-condensed-700', 48),
    'k-ctitle': ('barlow-condensed-700', 19),
    'k-ctag': ('barlow-600', 11),
    'k-badge': ('barlow-condensed-700', 13),
}
_fonts = {}


def _font(name):
    if name not in _fonts:
        f = TTFont(FONT_DIR / f'{name}.woff2')
        _fonts[name] = (f.getBestCmap(), f['hmtx'], f['head'].unitsPerEm)
    return _fonts[name]


def w(s, cls):
    """Width of s in page units when set in the style of css class cls."""
    font, size = FONTS[cls]
    cmap, hmtx, upm = _font(font)
    fallback = cmap[ord('n')]
    return sum(hmtx[cmap.get(ord(ch), fallback)][0] for ch in s) * size / upm


def missing_chars(s, cls):
    cmap = _font(FONTS[cls][0])[0]
    return sorted({ch for ch in s if ord(ch) not in cmap})


def wrap(s, cls, limit):
    lines, cur = [], ''
    for word in s.split():
        trial = f'{cur} {word}'.strip()
        if cur and w(trial, cls) > limit:
            lines.append(cur)
            cur = word
        else:
            cur = trial
    lines.append(cur)
    return lines


def esc(s):
    return html.escape(s, quote=True)


def t(x, y, s, cls, anchor=None, fill=None):
    a = f' text-anchor="{anchor}"' if anchor else ''
    f = f' style="fill:{fill}"' if fill else ''
    return f'<text x="{x:.1f}" y="{y:.1f}" class="{cls}"{a}{f}>{esc(s)}</text>'


def hexagon(cx, cy, r, **attrs):
    pts = ' '.join(f'{cx + r * math.cos(math.radians(a)):.1f},{cy + r * math.sin(math.radians(a)):.1f}'
                   for a in range(-90, 270, 60))
    extra = ' '.join(f'{k.replace("_", "-")}="{v}"' for k, v in attrs.items())
    return f'<polygon points="{pts}" {extra}/>'


# ---------------------------------------------------------------- geometry
# The controller is drawn in its own coordinates, then placed at TX,TY with scale S.
TX, TY, S = 308, 298, 1.1


def G(x, y):
    """Controller coordinates -> page coordinates."""
    return (TX + S * x, TY + S * y)


@dataclass(frozen=True)
class Circle:
    cx: float
    cy: float
    r: float


@dataclass(frozen=True)
class Rect:
    x0: float
    y0: float
    x1: float
    y1: float


@dataclass(frozen=True)
class Seg:
    a: tuple
    b: tuple


def circ(x, y, r):
    cx, cy = G(x, y)
    return Circle(cx, cy, r * S)


def box(x0, y0, x1, y1):
    a, b = G(x0, y0), G(x1, y1)
    return Rect(a[0], a[1], b[0], b[1])


@dataclass(frozen=True)
class Button:
    chip: tuple      # ('text', label) or ('icon', face symbol name)
    home: str        # where its callout goes by default: 'left', 'right' or 'top'
    shape: object    # the visible button, in page coordinates; leaders end on it
    group: str       # a stick and its press share one drawing
    approach: dict   # side -> page y its leader comes in at, when that isn't the button's own y

    def pref(self, side):
        """Where a callout on this side would ideally sit: y for the columns, x for the top band."""
        if side == 'top':
            return center(self.shape)[0]
        return self.approach.get(side, center(self.shape)[1])


def _b(chip, home, shape, group, approach=None):
    return Button(chip, home, shape, group, approach or {})


# Button ids. The order here is the order of the schema enum and of ties when stacking.
BUTTONS = {
    'L2': _b(('text', 'L2'), 'top', box(60, -26, 136, -2), 'L2'),
    'L1': _b(('text', 'L1'), 'left', box(50, -2, 146, 22), 'L1'),
    'R2': _b(('text', 'R2'), 'top', box(304, -26, 380, -2), 'R2'),
    'R1': _b(('text', 'R1'), 'right', box(294, -2, 390, 22), 'R1'),
    'touchpad': _b(('text', 'Touchpad'), 'top', box(150, 18, 290, 84), 'touchpad'),
    'share': _b(('text', 'Share'), 'left', box(119, 22, 130, 46), 'share'),
    'options': _b(('text', 'Options'), 'right', box(310, 22, 321, 46), 'options'),
    # PS is boxed in by the touchpad, D-pad, sticks and face buttons; its line comes up
    # between the sticks, so its callout belongs at the bottom of a column.
    'ps': _b(('text', 'PS'), 'left', circ(220, 122, 9), 'ps', {'left': G(0, 240)[1], 'right': G(0, 240)[1]}),
    'dpad_up': _b(('text', 'D-pad up'), 'left', box(90, 60, 110, 88), 'dpad_up'),
    'dpad_left': _b(('text', 'D-pad left'), 'left', box(65, 85, 93, 105), 'dpad_left', {'right': G(0, 142)[1]}),
    # From the left, the line to D-pad right goes under the D-pad, so its callout belongs
    # below D-pad down's; the same for D-pad left from the right.
    'dpad_right': _b(('text', 'D-pad right'), 'left', box(107, 85, 135, 105), 'dpad_right', {'left': G(0, 142)[1]}),
    'dpad_down': _b(('text', 'D-pad down'), 'left', box(90, 102, 110, 130), 'dpad_down'),
    'triangle': _b(('icon', 'triangle'), 'right', circ(342, 67, 15), 'triangle'),
    'square': _b(('icon', 'square'), 'right', circ(309, 100, 15), 'square'),
    'circle': _b(('icon', 'circle'), 'right', circ(375, 100, 15), 'circle'),
    'cross': _b(('icon', 'cross'), 'right', circ(342, 133, 15), 'cross'),
    'left_stick': _b(('text', 'Left stick'), 'left', circ(168, 165, 24), 'left_stick'),
    'left_stick_button': _b(('text', 'L3'), 'left', circ(168, 165, 24), 'left_stick'),
    'right_stick': _b(('text', 'Right stick'), 'right', circ(272, 165, 24), 'right_stick'),
    'right_stick_button': _b(('text', 'R3'), 'right', circ(272, 165, 24), 'right_stick'),
}
WELLS = {'left_stick': circ(168, 165, 34), 'right_stick': circ(272, 165, 34)}
FACE_NAMES = {'triangle': 'Triangle', 'square': 'Square', 'circle': 'Circle', 'cross': 'Cross'}


def label(button):
    kind, value = BUTTONS[button].chip
    return FACE_NAMES[value] if kind == 'icon' else value


def center(shape):
    if isinstance(shape, Circle):
        return (shape.cx, shape.cy)
    return ((shape.x0 + shape.x1) / 2, (shape.y0 + shape.y1) / 2)


def dist(p, q):
    return math.hypot(p[0] - q[0], p[1] - q[1])


def seg_point_dist(p, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    length2 = dx * dx + dy * dy
    k = 0.0 if length2 == 0 else max(0.0, min(1.0, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / length2))
    return math.hypot(a[0] + k * dx - p[0], a[1] + k * dy - p[1])


def seg_hits_rect(a, b, r, m):
    """Liang-Barsky: does segment ab touch rect r grown by m?"""
    x0, y0, x1, y1 = r.x0 - m, r.y0 - m, r.x1 + m, r.y1 + m
    t0, t1 = 0.0, 1.0
    dx, dy = b[0] - a[0], b[1] - a[1]
    for p, q in ((-dx, a[0] - x0), (dx, x1 - a[0]), (-dy, a[1] - y0), (dy, y1 - a[1])):
        if p == 0:
            if q < 0:
                return False
        else:
            k = q / p
            if p < 0:
                t0 = max(t0, k)
            else:
                t1 = min(t1, k)
            if t0 > t1:
                return False
    return True


def segs_cross(a, b, c, d):
    def orient(p, q, r):
        return (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])
    return orient(a, b, c) * orient(a, b, d) < 0 and orient(c, d, a) * orient(c, d, b) < 0


def segs_dist(a, b, c, d):
    if segs_cross(a, b, c, d):
        return 0.0
    return min(seg_point_dist(a, c, d), seg_point_dist(b, c, d),
               seg_point_dist(c, a, b), seg_point_dist(d, a, b))


def blocked(a, b, obstacles):
    for shape, m in obstacles:
        if isinstance(shape, Circle):
            if seg_point_dist((shape.cx, shape.cy), a, b) < shape.r + m:
                return True
        elif isinstance(shape, Rect):
            if seg_hits_rect(a, b, shape, m):
                return True
        elif segs_dist(a, b, shape.a, shape.b) < m:
            return True
    return False


def attach(shape, p):
    """Where a leader arriving from p ends: on a round button's rim, just inside a flat one."""
    cx, cy = center(shape)
    dx, dy = p[0] - cx, p[1] - cy
    d = math.hypot(dx, dy) or 1.0
    if isinstance(shape, Circle):
        return (cx + shape.r * dx / d, cy + shape.r * dy / d)
    hx, hy = (shape.x1 - shape.x0) / 2, (shape.y1 - shape.y0) / 2
    k = min(hx / abs(dx) if dx else math.inf, hy / abs(dy) if dy else math.inf)
    inset = min(6.0, 0.12 * min(2 * hx, 2 * hy))
    return (cx + dx * k - inset * dx / d, cy + dy * k - inset * dy / d)


def turn_angle(a, b, c):
    v1 = (b[0] - a[0], b[1] - a[1])
    v2 = (c[0] - b[0], c[1] - b[1])
    n = math.hypot(*v1) * math.hypot(*v2)
    if n == 0:
        return 180.0
    return math.degrees(math.acos(max(-1.0, min(1.0, (v1[0] * v2[0] + v1[1] * v2[1]) / n))))


def obstacles_for(button):
    """Every other button (grown by a margin for the leader's white halo), and the stick wells."""
    group = BUTTONS[button].group
    seen, out = set(), []
    for b in BUTTONS.values():
        if b.group != group and b.group not in seen:
            seen.add(b.group)
            out.append((b.shape, 4))
    out += [(well, 1.5) for g, well in WELLS.items() if g != group]
    return out


def route(start, button, obstacles, direction):
    """Leader from start to the button: straight if clear, else with one bend. None if no path."""
    shape = BUTTONS[button].shape
    end = attach(shape, start)
    if not blocked(start, end, obstacles):
        return [start, end]
    own = [(shape, 3)]
    candidates = []
    for wx in range(306, 796, 7):
        for wy in range(264, 646, 7):
            if direction == 'right' and wx < start[0] + 24:
                continue
            if direction == 'left' and wx > start[0] - 24:
                continue
            if direction == 'down' and wy < start[1] + 14:
                continue
            bend = (wx, wy)
            e = attach(shape, bend)
            last = dist(bend, e)
            turn = turn_angle(start, bend, e)
            if last < 16 or turn > 150:
                continue
            candidates.append((dist(start, bend) + last + 0.8 * turn, bend, e))
    candidates.sort()
    for _, bend, e in candidates:
        if not blocked(start, bend, obstacles + own) and not blocked(bend, e, obstacles):
            return [start, bend, e]
    return None


def isotonic(q):
    """Pool-adjacent-violators: the nondecreasing sequence closest to q (least squares)."""
    blocks = []
    for v in q:
        blocks.append([v, 1])
        while len(blocks) > 1 and blocks[-2][0] / blocks[-2][1] > blocks[-1][0] / blocks[-1][1]:
            s, c = blocks.pop()
            blocks[-1][0] += s
            blocks[-1][1] += c
    out = []
    for s, c in blocks:
        out += [s / c] * c
    return out


def stack(items, lo, hi, gaps):
    """Place items (pref, extent before, extent after), in order, as near pref as they can be
    without overlapping, all within lo..hi. Uses the widest gap in gaps that fits.
    Returns positions, or None if they don't fit even with the smallest gap."""
    if not items:
        return []
    for gap in gaps:
        off = [0.0]
        for prev, cur in zip(items, items[1:]):
            off.append(off[-1] + prev[2] + gap + cur[1])
        lower = lo + items[0][1]
        upper = hi - items[-1][2] - off[-1]
        if lower <= upper:
            fit = isotonic([pref - o for (pref, _, _), o in zip(items, off)])
            return [min(max(v, lower), upper) + o for v, o in zip(fit, off)]
    return None


# ---------------------------------------------------------------- controller drawing
BODY = ('M 70 30 C 110 14, 160 12, 220 12 C 280 12, 330 14, 370 30 '
        'C 410 42, 430 72, 436 120 C 444 190, 442 250, 416 270 '
        'C 396 286, 360 282, 344 258 C 330 236, 316 214, 292 208 '
        'C 262 202, 178 202, 148 208 C 124 214, 110 236, 96 258 '
        'C 80 282, 44 286, 24 270 C -2 250, -4 190, 4 120 '
        'C 10 72, 30 42, 70 30 Z')

FACE = {'triangle': (342, 67), 'square': (309, 100), 'circle': (375, 100), 'cross': (342, 133)}
STICKS = {'left_stick': (168, 165), 'right_stick': (272, 165)}
DPAD = {
    'dpad_up': '90,60 110,60 110,78 100,88 90,78',
    'dpad_down': '90,130 110,130 110,112 100,102 90,112',
    'dpad_left': '65,85 83,85 93,95 83,105 65,105',
    'dpad_right': '135,85 117,85 107,95 117,105 135,105',
}
DPAD_ARROWS = {
    'dpad_up': '100,65 95.5,72 104.5,72',
    'dpad_down': '100,125 95.5,118 104.5,118',
    'dpad_left': '70,95 77,90.5 77,99.5',
    'dpad_right': '130,95 123,90.5 123,99.5',
}


def face_symbol(name, cx, cy, color, size=1.0):
    k = size
    if name == 'cross':
        d = 5.5 * k
        return (f'<path d="M {cx - d:.1f} {cy - d:.1f} L {cx + d:.1f} {cy + d:.1f} '
                f'M {cx + d:.1f} {cy - d:.1f} L {cx - d:.1f} {cy + d:.1f}" '
                f'stroke="{color}" stroke-width="2" stroke-linecap="round" fill="none"/>')
    if name == 'circle':
        return f'<circle cx="{cx}" cy="{cy}" r="{6 * k:.1f}" stroke="{color}" stroke-width="2" fill="none"/>'
    if name == 'square':
        d = 5.5 * k
        return (f'<rect x="{cx - d:.1f}" y="{cy - d:.1f}" width="{2 * d:.1f}" height="{2 * d:.1f}" '
                f'stroke="{color}" stroke-width="2" fill="none"/>')
    if name == 'triangle':
        return (f'<polygon points="{cx:.1f},{cy - 6.5 * k:.1f} {cx - 6.4 * k:.1f},{cy + 4.5 * k:.1f} '
                f'{cx + 6.4 * k:.1f},{cy + 4.5 * k:.1f}" stroke="{color}" stroke-width="2" '
                f'stroke-linejoin="round" fill="none"/>')
    raise ValueError(name)


def controller(used, owners=None):
    """The controller, with the used buttons filled in. On the combined page, owners maps a
    button (or its group) to the gamepads that use it, and the fill shows which."""
    used = set(used) | {BUTTONS[b].group for b in used}

    def look(key):
        if key in used:
            fill = HONEY
            if owners is not None:
                who = owners.get(key, ())
                fill = BOTH_FILL if len(who) > 1 else GP_FILL[min(who)]
            return f'fill="{fill}" stroke="{INK}" stroke-width="2.2"'
        return f'fill="{WAX}" stroke="{WAX_LINE}" stroke-width="1.6"'

    def mark(key):
        return INK if key in used else WAX_MARK

    out = [f'<g transform="translate({TX} {TY}) scale({S})">']
    out.append('<!-- shoulder buttons: triggers (L2/R2) sit behind the bumpers (L1/R1) -->')
    for key, (x, y, wd, ht, rx) in (('L2', (60, -26, 76, 40, 14)), ('R2', (304, -26, 76, 40, 14)),
                                    ('L1', (50, -2, 96, 34, 12)), ('R1', (294, -2, 96, 34, 12))):
        out.append(f'<rect x="{x}" y="{y}" width="{wd}" height="{ht}" rx="{rx}" {look(key)}/>')
        out.append(t(x + wd / 2, y + (17 if key.endswith('2') else 16), key, 'k-pad', 'middle', mark(key)))
    out.append(f'<path d="{BODY}" fill="{PAPER}" stroke="{INK}" stroke-width="2.6" stroke-linejoin="round"/>')
    out.append(f'<rect x="150" y="18" width="140" height="66" rx="10" {look("touchpad")}/>')
    out.append(f'<rect x="119" y="22" width="11" height="24" rx="5.5" {look("share")}/>')
    out.append(f'<rect x="310" y="22" width="11" height="24" rx="5.5" {look("options")}/>')
    out.append(f'<circle cx="220" cy="122" r="9" {look("ps")}/>')
    for key, pts in DPAD.items():
        out.append(f'<polygon points="{pts}" stroke-linejoin="round" {look(key)}/>')
        out.append(f'<polygon points="{DPAD_ARROWS[key]}" fill="{mark(key)}"/>')
    for key, (cx, cy) in FACE.items():
        out.append(f'<circle cx="{cx}" cy="{cy}" r="15" {look(key)}/>')
        out.append(face_symbol(key, cx, cy, mark(key)))
    for key, (cx, cy) in STICKS.items():
        well = INK if key in used else WAX_LINE
        out.append(f'<circle cx="{cx}" cy="{cy}" r="34" fill="none" stroke="{well}" stroke-width="1.4"/>')
        out.append(f'<circle cx="{cx}" cy="{cy}" r="24" {look(key)}/>')
        out.append(f'<circle cx="{cx}" cy="{cy}" r="15" fill="none" stroke="{mark(key)}" stroke-width="1.2"/>')
    out.append('</g>')
    return '\n'.join(out)


# ---------------------------------------------------------------- callouts
COLS = {'left': (40, 295), 'right': (805, 1060)}
COL_W = 255
COL_TOP, COL_BOTTOM = 228, 640       # callouts in the side columns stay inside this band,
COL_TOP_CROWDED = 140                # or start this high when they don't fit otherwise
TOP_X0, TOP_X1 = 330, 770            # callouts above the controller stay inside this band
TOP_SHELF = 256                      # ... and sit on this line
TOP_MIN_W, TOP_MAX_W = 200, 440
MAX_LINES = 3
TAGS = {'toggle': 'Toggle', 'hold': 'Hold'}
TAG_STYLE = {
    'Toggle': (INK, PAPER, INK),
    'Hold': (HONEY, INK, INK),
}


def tag_width(tag):
    return w(tag, 'k-tag') + 18


def tag_pill(tag, x_right, y_top):
    fill, text_fill, stroke = TAG_STYLE[tag]
    width = tag_width(tag)
    x = x_right - width
    return (f'<rect x="{x:.1f}" y="{y_top:.1f}" width="{width:.1f}" height="20" rx="10" '
            f'fill="{fill}" stroke="{stroke}" stroke-width="1.4"/>'
            + t(x + width / 2, y_top + 14.5, tag, 'k-tag', 'middle', text_fill))


def chip_width(spec):
    kind, value = spec
    return 28 if kind == 'icon' else w(value, 'k-chip') + 16


def chip(spec, x, y_top):
    """Dark key cap naming the physical button."""
    kind, value = spec
    width = chip_width(spec)
    if kind == 'icon':
        return (f'<rect x="{x:.1f}" y="{y_top:.1f}" width="{width}" height="24" rx="5" fill="{INK}"/>'
                + face_symbol(value, x + width / 2, y_top + 12, PAPER, 0.95))
    return (f'<rect x="{x:.1f}" y="{y_top:.1f}" width="{width:.1f}" height="24" rx="5" fill="{INK}"/>'
            + t(x + width / 2, y_top + 17.5, value, 'k-chip', 'middle', PAPER))


def leader(points):
    d = 'M ' + ' L '.join(f'{x:.1f} {y:.1f}' for x, y in points)
    ex, ey = points[-1]
    return (f'<path d="{d}" fill="none" stroke="{PAPER}" stroke-width="6" stroke-linejoin="round" stroke-linecap="round"/>'
            f'<path d="{d}" fill="none" stroke="{INK}" stroke-width="1.6" stroke-linejoin="round"/>'
            f'<circle cx="{ex:.1f}" cy="{ey:.1f}" r="4" fill="{INK}" stroke="{PAPER}" stroke-width="1.5"/>')


class Callout:
    def __init__(self, control, side):
        self.c = control
        self.button = control['button']
        self.side = side
        self.chip = BUTTONS[self.button].chip
        self.chip_w = chip_width(self.chip)
        self.tag = TAGS.get(control['tag'])
        self.tag_w = tag_width(self.tag) if self.tag else 0.0
        self.lines = control['lines']
        self.target = center(BUTTONS[self.button].shape)
        self.pref = BUTTONS[self.button].pref(side)
        self.points = []
        # side columns: shelf is the line under the title; top band: x0..x1, shelf fixed
        self.shelf = 0.0
        self.x0 = self.x1 = 0.0
        if side == 'top':
            first = w(self.lines[0], 'k-desc') + (self.tag_w + 12 if self.tag else 0) if self.lines else 0
            rest = [w(s, 'k-desc') for s in self.lines[1:]]
            self.width = max([TOP_MIN_W, self.chip_w + 10 + w(control['title'], 'k-title'), first] + rest) + 4
        else:
            self.width = COL_W

    @property
    def base(self):     # title baseline (band above the controller)
        return TOP_SHELF - 12 - 22 * (len(self.lines) - 1) - 26

    @property
    def top(self):      # top edge (band above the controller)
        return self.base - 21

    @property
    def before(self):   # extent above the shelf (side columns)
        return 34

    @property
    def after(self):    # extent below the shelf (side columns)
        return 30 + 22 * (len(self.lines) - 1)

    def start(self):
        if self.side == 'left':
            return (COLS['left'][1], self.shelf)
        if self.side == 'right':
            return (COLS['right'][0], self.shelf)
        lx = min(max(self.target[0], self.x0 + 24), self.x1 - 24)
        return (lx, TOP_SHELF)

    def svg(self):
        c = self.c
        out = [f'<!-- {label(self.button)}: {c["title"]} -->', '<g>']
        if self.side == 'top':
            x0, x1, base = self.x0, self.x1, self.base
            out.append(chip(self.chip, x0, base - 21))
            out.append(t(x0 + self.chip_w + 10, base, c['title'], 'k-title'))
            y = base + 26
            for i, line in enumerate(self.lines):
                out.append(t(x0, y + 22 * i, line, 'k-desc'))
            if self.tag:
                out.append(tag_pill(self.tag, x1, y - 15))
            out.append(f'<line x1="{x0:.1f}" y1="{TOP_SHELF}" x2="{x1:.1f}" y2="{TOP_SHELF}" '
                       f'stroke="{INK}" stroke-width="1.6"/>')
        else:
            x0, x1 = COLS[self.side]
            shelf = self.shelf
            out.append(chip(self.chip, x0, shelf - 33))
            out.append(t(x0 + self.chip_w + 10, shelf - 12, c['title'], 'k-title'))
            if self.tag:
                out.append(tag_pill(self.tag, x1, shelf + 9))
            for i, line in enumerate(self.lines):
                out.append(t(x0, shelf + 24 + 22 * i, line, 'k-desc'))
            out.append(f'<line x1="{x0}" y1="{shelf:.1f}" x2="{x1}" y2="{shelf:.1f}" '
                       f'stroke="{INK}" stroke-width="1.6"/>')
        out.append(leader(self.points))
        out.append('</g>')
        return '\n'.join(out)


def text_problems(co, where):
    """Lines and titles too wide for their space."""
    problems = []
    c = co.c
    if len(co.lines) > MAX_LINES:
        problems.append(f'{where}: has {len(co.lines)} description lines; at most {MAX_LINES} fit.')
    if co.side == 'top':
        if co.width > TOP_MAX_W:
            problems.append(f'{where}: is {co.width:.0f} px wide above the controller; at most {TOP_MAX_W} fit. '
                            'Shorten its longest line or title.')
        return problems
    limit = COL_W - co.chip_w - 10
    tw = w(c['title'], 'k-title')
    if tw > limit:
        problems.append(f'{where}: the title "{c["title"]}" is {tw:.0f} px wide; only {limit:.0f} px fit '
                        f'next to the {label(co.button)} key. Use a shorter title.')
    for i, line in enumerate(co.lines):
        limit = COL_W - (co.tag_w + 10 if i == 0 and co.tag else 0)
        lw = w(line, 'k-desc')
        if lw > limit:
            why = f' (the first line shares its row with the {co.tag} tag)' if i == 0 and co.tag else ''
            problems.append(f'{where}: line {i + 1} "{line}" is {lw:.0f} px wide; the limit is {limit:.0f} px{why}. '
                            'Reword it or move words to another line.')
    return problems


def try_layout(page, sides):
    """Lay out one page with the given button -> side choice. Returns (callouts, problems)."""
    n, role = page['gamepad'], page['role']
    callouts = [Callout(c, sides[c['button']]) for c in page['controls']]
    problems = []
    order = {b: i for i, b in enumerate(BUTTONS)}

    def where(co):
        return f'Page {n} ({role}), {label(co.button)} "{co.c["title"]}"'

    for co in callouts:
        problems += text_problems(co, where(co))

    for side in ('left', 'right'):
        group = sorted((co for co in callouts if co.side == side), key=lambda co: (co.pref, order[co.button]))
        items = [(co.pref, co.before, co.after) for co in group]
        pos = (stack(items, COL_TOP, COL_BOTTOM, (24, 20, 16, 12))
               or stack(items, COL_TOP_CROWDED, COL_BOTTOM, (24, 20, 16, 12, 8)))
        if pos is None:
            need = sum(co.before + co.after for co in group) + 8 * (len(group) - 1)
            lines = sum(len(co.lines) for co in group)
            problems.append(
                f'Page {n} ({role}), {side} side: its {len(group)} callouts ({lines} description lines) need '
                f'{need:.0f} px of height but only {COL_BOTTOM - COL_TOP_CROWDED} px fit (each extra line takes 22 px). '
                'Use fewer description lines, move a note-worthy detail into the notes, or put one control '
                "elsewhere with place: 'top'.")
            pos = [COL_TOP + 34 + i * 70 for i in range(len(group))]   # keep going to find more problems
        for co, y in zip(group, pos):
            co.shelf = y

    top = sorted((co for co in callouts if co.side == 'top'), key=lambda co: (co.pref, order[co.button]))
    pos = stack([(co.pref, co.width / 2, co.width / 2) for co in top], TOP_X0, TOP_X1, (28, 20))
    if pos is None:
        problems.append(
            f'Page {n} ({role}), above the controller: {", ".join(label(co.button) for co in top)} need '
            f'{sum(co.width for co in top) + 20 * (len(top) - 1):.0f} px of width but only {TOP_X1 - TOP_X0} px fit. '
            "Shorten their lines, or move one to its side with place: 'left' or 'right'.")
        pos = [TOP_X0 + co.width / 2 for co in top]
    for co, x in zip(top, pos):
        co.x0, co.x1 = x - co.width / 2, x + co.width / 2

    # Leaders: the band above first, then each column from the top down. Each leader avoids
    # the other buttons and the leaders already drawn. If some can't find a path, try again
    # with those drawn first.
    order_ = top + sorted((co for co in callouts if co.side != 'top'), key=lambda co: (co.shelf, co.side))
    # Lines from the side columns must not cut through the callouts above the controller.
    top_boxes = [(Rect(co.x0 - 6, co.top - 4, co.x1 + 6, TOP_SHELF + 3), 0) for co in top]
    for _ in range(3):
        failed = route_all(order_, top_boxes)
        if not failed:
            break
        order_ = failed + [co for co in order_ if co not in failed]
    for co in failed:
        problems.append(f'{where(co)}: there is no clear path for the line from its callout to the button '
                        '(it would cross another button or line). Try a different place for it.')
    return callouts, problems


def route_all(callouts, top_boxes):
    """Route every leader in the given order; returns the callouts that got no path."""
    drawn, failed = [], []
    for co in callouts:
        direction = {'left': 'right', 'right': 'left', 'top': 'down'}[co.side]
        extra = [] if co.side == 'top' else top_boxes
        points = route(co.start(), co.button, obstacles_for(co.button) + drawn + extra, direction)
        if points is None:
            failed.append(co)
            points = [co.start(), attach(BUTTONS[co.button].shape, co.start())]
        co.points = points
        drawn += [(Seg(a, b), 7) for a, b in zip(points, points[1:])]
        drawn.append((Circle(points[-1][0], points[-1][1], 4), 5))
    return failed


# Buttons near the top of the controller, whose callouts can move above it when a column is full
CAN_GO_UP = ('L1', 'R1', 'share', 'options')


def layout_page(page, attempt=None):
    """Pick the first side assignment that fits. L2/R2 go above the controller if there's room,
    else beside it; if a column is still too full, a button near the top moves above it."""
    auto = [c['button'] for c in page['controls'] if c['place'] == 'auto']
    base = {c['button']: c['place'] if c['place'] != 'auto' else BUTTONS[c['button']].home
            for c in page['controls']}
    options = [base]
    alt = dict(base)
    for b in auto:
        if b in ('L2', 'R2'):
            alt[b] = 'left' if b == 'L2' else 'right'
    if alt != base:
        options.append(alt)
    for b in auto:
        if b in CAN_GO_UP:
            options += [dict(o, **{b: 'top'}) for o in options[:2]]
    results = []
    for sides in options:
        callouts, problems = (attempt or try_layout)(page, sides)
        if not problems:
            return callouts, problems
        results.append((callouts, problems))
    return min(results, key=lambda r: len(r[1]))


# ---------------------------------------------------------------- page furniture
TAG_HELP = (('Toggle', 'Press to start, press again to stop'),
            ('Hold', 'Works only while you hold it'))
CONNECT = {1: 'hold Options and press Cross', 2: 'hold Options and press Circle'}
NOTE_X, NOTE_LIMIT, NOTE_TOP, NOTE_BOTTOM = 458, 1036 - 458, 710, 796


def header(p, program):
    n = p['gamepad']
    return '\n'.join([
        hexagon(84, 82, 46, fill=HONEY, stroke=INK, stroke_width=2.6),
        t(84, 103, str(n), 'k-num', 'middle', INK),
        t(148, 92, p['role'], 'k-role'),
        t(150, 120, f'Gamepad {n} in the {program} program', 'k-sub', fill=INK_SOFT),
        t(1060, 84, f'Connect as gamepad {n}:', 'k-conn-b', 'end'),
        t(1060, 106, CONNECT[n], 'k-conn', 'end'),
    ])


def note_lines(note):
    return wrap(note, 'k-note', NOTE_LIMIT)


def footer(p, source_line):
    n = p['gamepad']
    out = [f'<rect x="40" y="650" width="1020" height="160" rx="12" fill="{PANEL}" stroke="{WAX_LINE}" stroke-width="1"/>',
           t(66, 682, 'Key', 'k-head')]
    rows = [
        (f'<circle cx="75" cy="704" r="9" fill="{HONEY}" stroke="{INK}" stroke-width="1.8"/>', 'Does something in this program'),
        (f'<circle cx="75" cy="728" r="9" fill="{WAX}" stroke="{WAX_LINE}" stroke-width="1.6"/>', 'Not used'),
    ]
    for i, (icon, text) in enumerate(rows):
        out.append(icon)
        out.append(t(94, 710 + 24 * i, text, 'k-legend'))
    for i, (tag, text) in enumerate(TAG_HELP):
        y = 758 + 24 * i
        out.append(tag_pill(tag, 66 + tag_width(tag), y - 14.5))
        out.append(t(66 + tag_width(tag) + 10, y, text, 'k-legend'))
    out.append(f'<line x1="416" y1="668" x2="416" y2="792" stroke="{WAX_LINE}" stroke-width="1"/>')
    out.append(t(440, 682, 'Good to know', 'k-head'))
    y = NOTE_TOP
    for note in p['notes']:
        out.append(hexagon(446, y - 5.5, 5, fill=HONEY, stroke=INK, stroke_width=1))
        for line in note_lines(note):
            out.append(t(NOTE_X, y, line, 'k-note'))
            y += 21
    out.append(t(40, 836, source_line, 'k-src'))
    out.append(t(1060, 836, f'Page {n} of 2', 'k-src', 'end'))
    return '\n'.join(out)


def page_problems(p, program):
    n, role = p['gamepad'], p['role']
    problems = []
    if w(role, 'k-role') > 600:
        problems.append(f'Page {n}: the role "{role}" is too long for the page heading. Use one short word.')
    lines = sum(len(note_lines(note)) for note in p['notes'])
    room = (NOTE_BOTTOM - NOTE_TOP) // 21 + 1
    if lines > room:
        problems.append(f'Page {n} ({role}) notes: they wrap to {lines} lines but only {room} fit '
                        f'(each line holds about 95 characters, and each note starts a new line). '
                        'Shorten or drop the least important note.')
    for k, note in enumerate(p['notes']):
        wrapped = note_lines(note)
        if len(wrapped) > 1 and len(wrapped[-1].split()) == 1:
            problems.append(f'Page {n} note {k + 1}: it wraps and leaves "{wrapped[-1]}" alone on its last '
                            'line. Shorten it to fit one line (about 95 characters), or reword it.')
    if w(f'Gamepad {n} in the {program} program', 'k-sub') > 700:
        problems.append('The program name is too long for the page heading.')
    return problems


# ---------------------------------------------------------------- combined page
# One more page: a single controller showing both gamepads at once, the Driver's controls in
# blue and the Operator's in red. It is an overview, so each button gets its titles and tags
# only; the two full pages keep the descriptions. Each row also carries its gamepad number,
# so the page still reads when it is printed in black and white.
#
# Its wording comes from the two full pages, which have already passed their checks, so this
# page never refuses to draw: a title too long for its row is set smaller, then cut short,
# and anything else that doesn't fit is reported as a warning.
GP_INK = {1: '#1B5FB8', 2: '#C2301C'}     # gamepad -> its text and number badge
GP_FILL = {1: '#9CC3F5', 2: '#F5A99E'}    # gamepad -> its buttons on the controller
BOTH_FILL = 'url(#kc-both)'               # a button both gamepads use: half and half
C_SIZE, C_MIN_SIZE = FONTS['k-ctitle'][1], 14
C_ROW = 21                                # between title baselines above the controller
C_COL_TOP, C_COL_TOP_CROWDED, C_COL_BOTTOM = 228, 140, 676
C_TOP_MIN_W = 120


def small_tag_width(tag):
    return w(tag, 'k-ctag') + 14


def small_tag_pill(tag, x_right, y_top):
    fill, text_fill, stroke = TAG_STYLE[tag]
    width = small_tag_width(tag)
    x = x_right - width
    return (f'<rect x="{x:.1f}" y="{y_top:.1f}" width="{width:.1f}" height="16" rx="8" '
            f'fill="{fill}" stroke="{stroke}" stroke-width="1.2"/>'
            + t(x + width / 2, y_top + 11.8, tag, 'k-ctag', 'middle', text_fill))


def fit_title(title, room):
    """(text, font size) that fits in room: full size if it can, else smaller, else cut short."""
    full = w(title, 'k-ctitle')
    if full <= room:
        return title, C_SIZE
    size = max(C_MIN_SIZE, math.floor(10 * C_SIZE * room / full) / 10)
    text = title
    while len(text) > 1 and w(text + '…', 'k-ctitle') * size / C_SIZE > room:
        text = text[:-1].rstrip()
    return (title if text == title else text + '…'), size


class ComboCallout(Callout):
    """One button on the combined page: its key cap, then a row for each gamepad that uses it."""
    def __init__(self, control, side):
        super().__init__(control, side)
        self.rows = control['rows']           # [(gamepad, title, tag name or None)], gamepad 1 first
        self.indent = self.chip_w + 8         # rows start here, to the right of the key cap
        if side == 'top':
            need = max(self.indent + 20 + w(title, 'k-ctitle') + (small_tag_width(tag) + 8 if tag else 0)
                       for _, title, tag in self.rows) + 4
            self.width = min(max(need, C_TOP_MIN_W), TOP_MAX_W)
        else:
            self.width = COL_W

    @property
    def top(self):
        return TOP_SHELF - 9 - C_ROW * (len(self.rows) - 1) - 21

    @property
    def before(self):
        return 30

    @property
    def after(self):
        return 5 + 28 * (len(self.rows) - 1)

    def svg(self):
        n = len(self.rows)
        if self.side == 'top':
            x0, x1, rule = self.x0, self.x1, TOP_SHELF
            bases = [TOP_SHELF - 9 - C_ROW * (n - 1 - i) for i in range(n)]
        else:
            (x0, x1), rule = COLS[self.side], self.shelf
            bases = [rule - 9 + 28 * i for i in range(n)]    # the second row sits under the rule
        names = '; '.join(f'gamepad {g}: {title}' for g, title, _ in self.rows)
        out = [f'<!-- {label(self.button)}: {names} -->', '<g>', chip(self.chip, x0, bases[0] - 18.5)]
        tx = x0 + self.indent
        for (g, title, tag), base in zip(self.rows, bases):
            room = x1 - tx - 20 - (small_tag_width(tag) + 8 if tag else 0)
            text, size = fit_title(title, room)
            out.append(f'<circle cx="{tx + 8:.1f}" cy="{base - 6.5:.1f}" r="8" fill="{GP_INK[g]}"/>')
            out.append(t(tx + 8, base - 2, str(g), 'k-badge', 'middle', PAPER))
            out.append(f'<text x="{tx + 20:.1f}" y="{base:.1f}" class="k-ctitle" '
                       f'style="font-size:{size:g}px;fill:{GP_INK[g]}">{esc(text)}</text>')
            if tag:
                out.append(small_tag_pill(tag, x1, base - 14))
        out.append(f'<line x1="{x0:.1f}" y1="{rule:.1f}" x2="{x1:.1f}" y2="{rule:.1f}" '
                   f'stroke="{INK}" stroke-width="1.6"/>')
        out.append(leader(self.points))
        out.append('</g>')
        return '\n'.join(out)


def combined_page(content):
    """The two pages merged into one: a control per button, with a row for each gamepad using it."""
    by_button = {}
    for p in content['pages']:
        for c in p['controls']:
            by_button.setdefault(c['button'], []).append((p['gamepad'], c['title'], TAGS.get(c['tag'])))
    return {'controls': [{'button': b, 'place': 'auto', 'title': '', 'tag': 'none', 'lines': [],
                          'rows': sorted(by_button[b], key=lambda row: row[0])}
                         for b in BUTTONS if b in by_button]}


def try_combined(page, sides, flip=False):
    """try_layout for the combined page. Problems here are warnings: everything is still placed.
    Two buttons at the same height (Square and Circle, say) can stack in either order, and
    often only one order leaves a clear path for both lines; flip tries the other one."""
    callouts = [ComboCallout(c, sides[c['button']]) for c in page['controls']]
    problems = []
    order = {b: (-i if flip else i) for i, b in enumerate(BUTTONS)}

    for side in ('left', 'right'):
        group = sorted((co for co in callouts if co.side == side), key=lambda co: (co.pref, order[co.button]))
        items = [(co.pref, co.before, co.after) for co in group]
        pos = (stack(items, C_COL_TOP, C_COL_BOTTOM, (20, 16, 12, 9))
               or stack(items, C_COL_TOP_CROWDED, C_COL_BOTTOM, (16, 12, 9, 6, 3)))
        if pos is None:
            problems.append(f'Combined page, {side} side: its {len(group)} buttons don\'t fit in the column, '
                            'so some of them overlap.')
            step = (C_COL_BOTTOM - C_COL_TOP_CROWDED - 60) / max(1, len(group) - 1)
            pos = [C_COL_TOP_CROWDED + 30 + i * step for i in range(len(group))]
        for co, y in zip(group, pos):
            co.shelf = y

    top = sorted((co for co in callouts if co.side == 'top'), key=lambda co: (co.pref, order[co.button]))
    pos = stack([(co.pref, co.width / 2, co.width / 2) for co in top], TOP_X0, TOP_X1, (28, 20, 12))
    if pos is None:
        problems.append(f'Combined page, above the controller: {", ".join(label(co.button) for co in top)} '
                        "don't fit side by side, so they overlap.")
        step = (TOP_X1 - TOP_X0) / len(top)
        pos = [TOP_X0 + (i + 0.5) * step for i in range(len(top))]
    for co, x in zip(top, pos):
        co.x0, co.x1 = x - co.width / 2, x + co.width / 2

    order_ = top + sorted((co for co in callouts if co.side != 'top'), key=lambda co: (co.shelf, co.side))
    top_boxes = [(Rect(co.x0 - 6, co.top - 4, co.x1 + 6, TOP_SHELF + 3), 0) for co in top]
    for _ in range(3):
        failed = route_all(order_, top_boxes)
        if not failed:
            break
        order_ = failed + [co for co in order_ if co not in failed]
    for co in failed:
        problems.append(f'Combined page, {label(co.button)}: there is no clear path for its line, '
                        'so it crosses another button or line.')
    return callouts, problems


def combined_header(content):
    r1, r2 = (p['role'] for p in content['pages'])
    out = []
    for g, cx in ((1, 74), (2, 140)):
        out.append(hexagon(cx, 82, 36, fill=GP_INK[g], stroke=INK, stroke_width=2.6))
        out.append(t(cx, 98, str(g), 'k-num2', 'middle', PAPER))
    out += [t(192, 92, 'All Controls', 'k-role'),
            t(194, 120, f'{content["program"]}: {r1} in blue, {r2} in red', 'k-sub', fill=INK_SOFT),
            t(1060, 84, f'Gamepad 1: {CONNECT[1]}', 'k-conn', 'end'),
            t(1060, 106, f'Gamepad 2: {CONNECT[2]}', 'k-conn', 'end')]
    return '\n'.join(out)


def combined_footer(content, source_line):
    r1, r2 = (p['role'] for p in content['pages'])
    out = [f'<rect x="40" y="690" width="1020" height="112" rx="12" fill="{PANEL}" stroke="{WAX_LINE}" stroke-width="1"/>',
           t(66, 722, 'Key', 'k-head')]
    x = 120
    for fill, stroke, text in ((GP_FILL[1], INK, f'{r1} (gamepad 1)'), (GP_FILL[2], INK, f'{r2} (gamepad 2)'),
                               (BOTH_FILL, INK, 'Both'), (WAX, WAX_LINE, 'Not used')):
        out.append(f'<circle cx="{x + 9:.1f}" cy="716" r="9" fill="{fill}" stroke="{stroke}" stroke-width="1.8"/>')
        out.append(t(x + 26, 722, text, 'k-legend'))
        x += 26 + w(text, 'k-legend') + 34
    x = 120
    for tag, text in TAG_HELP:
        out.append(tag_pill(tag, x + tag_width(tag), 752 - 14.5))
        out.append(t(x + tag_width(tag) + 10, 752, text, 'k-legend'))
        x += tag_width(tag) + 10 + w(text, 'k-legend') + 34
    out.append(t(120, 782, f'This page only names what each button is for. The full sheet ({PDF_NAME}) '
                           'says what each one does.', 'k-legend', fill=INK_SOFT))
    out.append(t(40, 836, source_line, 'k-src'))
    return '\n'.join(out)


def build_combined(content, font_url='fonts/'):
    """Returns (html, warnings) for the one-page sheet. Call it only on content that build() accepted."""
    program = content['program']
    page = combined_page(content)
    callouts, warnings = layout_page(page, try_combined)
    if warnings:
        other = layout_page(page, lambda pg, sides: try_combined(pg, sides, flip=True))
        if len(other[1]) < len(warnings):
            callouts, warnings = other
    owners = {}
    for co in callouts:
        for key in (co.button, BUTTONS[co.button].group):
            owners.setdefault(key, set()).update(g for g, _, _ in co.rows)
    aria = (f'Both gamepads\' controls for {program}: '
            + '; '.join(f'{label(co.button)}: ' + ', '.join(f'gamepad {g} {title}' for g, title, _ in co.rows)
                        for co in callouts))
    parts = [f'<svg class="sheet" viewBox="0 0 1100 850" role="img" aria-label="{esc(aria)}" '
             f'xmlns="http://www.w3.org/2000/svg">',
             '<!-- ============ Both gamepads on one controller ============ -->',
             '<defs><linearGradient id="kc-both" x1="0" y1="0" x2="1" y2="0">'
             f'<stop offset="50%" stop-color="{GP_FILL[1]}"/><stop offset="50%" stop-color="{GP_FILL[2]}"/>'
             '</linearGradient></defs>',
             combined_header(content), controller(owners, owners)]
    parts += [co.svg() for co in callouts]
    parts.append(combined_footer(content, source_line(content)))
    parts.append('</svg>')
    about = (f'Both gamepads of opmodes/{SOURCE_NAME} on one landscape Letter page: gamepad 1 in blue,\n'
             f'  gamepad 2 in red. Print it from a browser (landscape, no margins) or use {COMBINED_PDF_NAME}.')
    return html_doc(f'{program}: both gamepads on one page', about, ['\n'.join(parts)], font_url), warnings



# ---------------------------------------------------------------- content checks
def content_problems(content):
    """Shape of cheatsheet.json: everything the layout relies on."""
    problems = []

    def text_ok(s, where, classes):
        if not isinstance(s, str) or not s.strip():
            problems.append(f'{where}: must be non-empty text.')
            return False
        if s != s.strip() or '  ' in s or '\n' in s:
            problems.append(f'{where}: "{s}" has extra spaces or a line break; use single spaces.')
        for cls in classes:
            bad = missing_chars(s, cls)
            if bad:
                problems.append(f'{where}: "{s}" uses {", ".join(repr(ch) for ch in bad)}, which the '
                                'sheet\'s font can\'t draw. Use plain letters, digits and punctuation.')
                break
        return True

    text_ok(content.get('program'), 'program', ['k-sub'])
    pages = content.get('pages')
    if not isinstance(pages, list) or [p.get('gamepad') if isinstance(p, dict) else None for p in pages] != [1, 2]:
        problems.append('pages: must be exactly two pages, for gamepad 1 then gamepad 2.')
        return problems
    for p in pages:
        n = p['gamepad']
        text_ok(p.get('role'), f'Page {n} role', ['k-role'])
        controls = p.get('controls')
        if not isinstance(controls, list):
            problems.append(f'Page {n}: controls must be a list.')
            continue
        seen = set()
        for i, c in enumerate(controls):
            where = f'Page {n} control {i + 1}'
            if not isinstance(c, dict):
                problems.append(f'{where}: must be an object.')
                continue
            b = c.get('button')
            if b not in BUTTONS:
                problems.append(f'{where}: unknown button {b!r}; use one of {", ".join(BUTTONS)}.')
                continue
            where = f'Page {n}, {label(b)}'
            if b in seen:
                problems.append(f'{where}: appears twice; give each button one callout.')
            seen.add(b)
            text_ok(c.get('title'), f'{where} title', ['k-title'])
            if c.get('tag') not in ('toggle', 'hold', 'none'):
                problems.append(f'{where}: tag must be "toggle", "hold" or "none".')
            if c.get('place') not in ('auto', 'top', 'left', 'right'):
                problems.append(f'{where}: place must be "auto", "top", "left" or "right".')
            lines = c.get('lines')
            if not isinstance(lines, list) or not lines:
                problems.append(f'{where}: lines must be a list of 1 to {MAX_LINES} short lines.')
            else:
                for k, line in enumerate(lines):
                    text_ok(line, f'{where} line {k + 1}', ['k-desc'])
        notes = p.get('notes')
        if not isinstance(notes, list):
            problems.append(f'Page {n}: notes must be a list.')
        else:
            for k, note in enumerate(notes):
                text_ok(note, f'Page {n} note {k + 1}', ['k-note'])
    return problems


# ---------------------------------------------------------------- the document
def css(font_url):
    faces = ''.join(
        f"@font-face {{ font-family: '{fam}'; font-weight: {wt}; font-display: block; "
        f"src: url({font_url}{file}.woff2) format('woff2'); }}\n"
        for fam, wt, file in (('Barlow', 400, 'barlow-400'), ('Barlow', 500, 'barlow-500'),
                              ('Barlow', 600, 'barlow-600'), ('Barlow Condensed', 600, 'barlow-condensed-600'),
                              ('Barlow Condensed', 700, 'barlow-condensed-700')))
    return faces + f"""
html {{ background: #E6DFD2; -webkit-print-color-adjust: exact; print-color-adjust: exact; }}
body {{ margin: 0; padding: 24px 12px; display: flex; flex-direction: column; align-items: center; gap: 24px; }}
.sheet {{ display: block; width: min(100%, 11in); height: auto; background: {PAPER};
          box-shadow: 0 1px 2px rgba(43, 33, 24, .2), 0 10px 28px rgba(43, 33, 24, .14); }}
@page {{ size: 11in 8.5in; margin: 0; }}
@media print {{
  html {{ background: none; }}
  body {{ display: block; padding: 0; }}
  .sheet {{ width: 11in; height: 8.5in; box-shadow: none; break-after: page; }}
  .sheet:last-of-type {{ break-after: auto; }}
}}

.sheet text {{ font-family: 'Barlow', 'Arial Narrow', Arial, sans-serif; fill: {INK}; }}
.sheet .k-num, .sheet .k-role, .sheet .k-title, .sheet .k-chip, .sheet .k-head, .sheet .k-pad {{
  font-family: 'Barlow Condensed', 'Arial Narrow', Arial, sans-serif; }}
.k-num {{ font-weight: 700; font-size: 62px; }}
.k-role {{ font-weight: 700; font-size: 60px; }}
.k-sub {{ font-weight: 500; font-size: 19px; }}
.k-conn-b {{ font-weight: 600; font-size: 17px; }}
.k-conn {{ font-weight: 400; font-size: 17px; }}
.k-title {{ font-weight: 700; font-size: 26px; }}
.k-chip {{ font-weight: 600; font-size: 16px; }}
.k-desc {{ font-weight: 400; font-size: 17.5px; }}
.k-tag {{ font-weight: 600; font-size: 13px; }}
.k-head {{ font-weight: 700; font-size: 21px; }}
.k-note, .k-legend {{ font-weight: 400; font-size: 16px; }}
.k-pad {{ font-weight: 700; font-size: 14px; }}
.k-src {{ font-weight: 400; font-size: 13px; }}
.sheet .k-src {{ fill: {INK_SOFT}; }}
.sheet .k-num2, .sheet .k-ctitle, .sheet .k-badge {{
  font-family: 'Barlow Condensed', 'Arial Narrow', Arial, sans-serif; }}
.k-num2 {{ font-weight: 700; font-size: 48px; }}
.k-ctitle {{ font-weight: 700; font-size: 19px; }}
.k-ctag {{ font-weight: 600; font-size: 11px; }}
.k-badge {{ font-weight: 700; font-size: 13px; }}
"""


def source_line(content):
    commit = (content.get('source_commit') or '')[:7]
    try:
        d = dt.date.fromisoformat(content.get('updated', ''))
        when = f' on {d.day} {d.strftime("%b")} {d.year}'
    except ValueError:
        when = ''
    made = f'Made from {SOURCE_NAME}' + (f' (commit {commit})' if commit else '') + when + '.'
    return made + ' When the button code changes, print a fresh copy from doc/controls on GitHub.'


def md(s):
    """Escapes the characters Markdown would read as formatting."""
    return ''.join('\\' + ch if ch in '\\`*_[]<>|' else ch for ch in s)


def build_text(content):
    """The same wording as the drawn sheet, as Markdown: readable as plain text, and as a
    formatted page on GitHub. Call it only on content that build() accepted."""
    program = content['program']
    out = [f'# {md(program)}: gamepad controls',
           '',
           f'<!-- Generated by doc/controls/generator/render.py from cheatsheet.json: don\'t edit this file,',
           '     edit cheatsheet.json (see README.md). -->',
           '',
           'The text version of the printable cheat sheet, with the same wording. '
           'The PDF and page images are linked from [README.md](README.md).',
           '',
           ' '.join(f'**{tag}**: {text[0].lower() + text[1:]}.' for tag, text in TAG_HELP)]
    for p in content['pages']:
        n = p['gamepad']
        out += ['', f'## Gamepad {n}: {md(p["role"])}', '',
                f'Connect as gamepad {n}: {CONNECT[n]}.', '']
        for c in p['controls']:
            tag = f' ({TAGS[c["tag"]].lower()})' if c['tag'] in TAGS else ''
            out.append(f'- **{label(c["button"])}**: {md(c["title"])}{tag}. ' + md(' '.join(c['lines'])))
        if p['notes']:
            out += ['', 'Good to know:', '']
            out += [f'- {md(note)}' for note in p['notes']]
    out += ['', '---', '', md(source_line(content)), '']
    return '\n'.join(out)


def build(content, font_url='fonts/'):
    """Returns (html, problems). The html is only meaningful when problems is empty."""
    problems = content_problems(content)
    if problems:
        return '', problems
    program = content['program']
    pages_svg = []
    for p in content['pages']:
        callouts, page_probs = layout_page(p)
        problems += page_probs + page_problems(p, program)
        aria = (f'Gamepad {p["gamepad"]} ({p["role"]}) controls for {program}: '
                + '; '.join(f'{label(co.button)}: {co.c["title"]}' for co in callouts))
        parts = [f'<svg class="sheet" viewBox="0 0 1100 850" role="img" aria-label="{esc(aria)}" '
                 f'xmlns="http://www.w3.org/2000/svg">',
                 f'<!-- ============ Page {p["gamepad"]}: gamepad {p["gamepad"]}, {p["role"]} ============ -->',
                 header(p, program), controller([c['button'] for c in p['controls']])]
        parts += [co.svg() for co in callouts]
        parts.append(footer(p, source_line(content)))
        parts.append('</svg>')
        pages_svg.append('\n'.join(parts))
    about = (f'Button cheat sheet for opmodes/{SOURCE_NAME}, one landscape Letter page per gamepad.\n'
             f'  Print it from a browser (landscape, no margins) or use {PDF_NAME}.')
    return html_doc(f'{program}: gamepad cheat sheet', about, pages_svg, font_url), problems


def html_doc(title, about, pages_svg, font_url):
    body = '\n'.join(pages_svg)
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{esc(title)}</title>
<!--
  {about}
  Generated by doc/controls/generator/render.py from cheatsheet.json: don't edit this file,
  edit cheatsheet.json (see README.md). Fonts: Barlow and Barlow Condensed
  (SIL Open Font License, see fonts/OFL.txt).
-->
<style>{css(font_url)}</style>
</head>
<body>
{body}
</body>
</html>
"""


# ---------------------------------------------------------------- PDF and PNG
def find_chrome():
    names = [os.environ.get('CHROME'), 'google-chrome', 'google-chrome-stable', 'chromium', 'chromium-browser',
             '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
             '/Applications/Chromium.app/Contents/MacOS/Chromium']
    for name in filter(None, names):
        path = shutil.which(name) or (name if os.path.isfile(name) else None)
        if path:
            return path
    raise SystemExit('Google Chrome or Chromium is needed to make the PDF; set CHROME to its path.')


def run(args):
    result = subprocess.run(args, capture_output=True, text=True)
    if result.returncode != 0:
        raise SystemExit(f'{Path(args[0]).name} failed:\n{result.stdout}{result.stderr}')
    return result.stdout


def make_pdf(html_path, pdf_path, page_count=2):
    args = [find_chrome(), '--headless=new', '--disable-gpu', '--no-pdf-header-footer',
            f'--print-to-pdf={pdf_path}', html_path.as_uri()]
    if os.environ.get('GITHUB_ACTIONS'):
        args.insert(1, '--no-sandbox')
    run(args)
    info = run(['pdfinfo', str(pdf_path)])
    pages = next((line.split()[-1] for line in info.splitlines() if line.startswith('Pages:')), '?')
    if pages != str(page_count):
        raise SystemExit(f'{Path(pdf_path).name} has {pages} pages instead of {page_count}.')
    fonts = run(['pdffonts', str(pdf_path)]).splitlines()[2:]
    other = [line.split()[0] for line in fonts if 'Barlow' not in line.split()[0]]
    if other:
        raise SystemExit(f'{Path(pdf_path).name} uses fonts other than Barlow ({", ".join(other)}): '
                         'a font file did not load, or the text has a character Barlow lacks.')


def make_pngs(pdf_path, out_dir, dpi, names):
    with tempfile.TemporaryDirectory() as tmp:
        run(['pdftoppm', '-r', str(dpi), '-png', str(pdf_path), f'{tmp}/page'])
        pages = sorted(Path(tmp).glob('page-*.png'))
        if len(pages) != len(names):
            raise SystemExit(f'pdftoppm made {len(pages)} images instead of {len(names)}.')
        out = []
        for src, name in zip(pages, names):
            dest = Path(out_dir) / name
            shutil.move(src, dest)
            out.append(dest)
        return out


def render_pngs(doc, out_dir, dpi, names=('page-1.png', 'page-2.png')):
    """Render html text (with absolute font URLs) to page PNGs in out_dir; used for reviews."""
    out_dir = Path(out_dir)
    html_path = out_dir / 'sheet.html'
    html_path.write_text(doc, encoding='utf-8')
    pdf_path = out_dir / 'sheet.pdf'
    make_pdf(html_path, pdf_path)
    return make_pngs(pdf_path, out_dir, dpi, names)


def load_content(path=CONTENT_FILE):
    with open(path, encoding='utf-8') as fh:
        return json.load(fh)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--check', action='store_true', help='only check cheatsheet.json')
    ap.add_argument('--force', action='store_true', help='rewrite the PDF and PNGs even if the HTML is unchanged')
    ap.add_argument('--content', type=Path, default=CONTENT_FILE, help='content file (default: cheatsheet.json)')
    ap.add_argument('--out', type=Path, default=OUT_DIR,
                    help='folder for the HTML, PDF and PNGs (default: doc/controls/out)')
    args = ap.parse_args()

    content = load_content(args.content)
    font_url = '../fonts/' if args.out.resolve() == OUT_DIR else FONT_DIR.as_uri() + '/'
    doc, problems = build(content, font_url)
    if problems:
        print('The cheat sheet has problems, so nothing was written:')
        for msg in problems:
            print('  - ' + msg)
        return 1
    if args.check:
        print('cheatsheet.json is OK')
        return 0

    out = args.out
    out.mkdir(parents=True, exist_ok=True)
    combined, warnings = build_combined(content, font_url)
    for msg in warnings:    # the one-page sheet is still drawn; see build_combined
        print(f'::warning::{msg}' if os.environ.get('GITHUB_ACTIONS') else f'Warning: {msg}')
    html_path, combined_html_path = out / HTML_NAME, out / COMBINED_HTML_NAME
    text_path = args.content.resolve().parent / TEXT_NAME
    text = build_text(content)
    text_unchanged = text_path.exists() and text_path.read_text(encoding='utf-8') == text
    unchanged = all(path.exists() and path.read_text(encoding='utf-8') == html_text
                    for path, html_text in ((html_path, doc), (combined_html_path, combined)))
    complete = all((out / name).exists() for name in (PDF_NAME, *PNG_NAMES, COMBINED_PDF_NAME, COMBINED_PNG_NAME))
    if unchanged and complete and not args.force:
        if text_unchanged:
            print('The cheat sheet is already up to date.')
        else:
            text_path.write_text(text, encoding='utf-8')
            print(f'Wrote {text_path}; the drawn sheet is already up to date.')
        return 0
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        made = []
        for html_text, html_name, pdf_name, png_names in (
                (doc, HTML_NAME, PDF_NAME, PNG_NAMES),
                (combined, COMBINED_HTML_NAME, COMBINED_PDF_NAME, (COMBINED_PNG_NAME,))):
            tmp_html = Path(tmp) / html_name
            tmp_html.write_text(html_text.replace(f'url({font_url}', f'url({FONT_DIR.as_uri()}/'), encoding='utf-8')
            tmp_pdf = Path(tmp) / pdf_name
            make_pdf(tmp_html, tmp_pdf, len(png_names))
            made += [tmp_pdf] + make_pngs(tmp_pdf, tmp, 300, png_names)
        for src in made:    # only once every file has been made, so the two sheets never disagree
            shutil.move(src, out / src.name)
    html_path.write_text(doc, encoding='utf-8')
    combined_html_path.write_text(combined, encoding='utf-8')
    text_path.write_text(text, encoding='utf-8')   # last, so it never gets ahead of the drawn sheet
    print(f'Wrote {text_path}, and in {out}: {PDF_NAME} and {len(PNG_NAMES)} page images, '
          f'{COMBINED_PDF_NAME} and {COMBINED_PNG_NAME}, and the HTML they were made from')
    return 0


if __name__ == '__main__':
    sys.exit(main())
