"""Spiele-DE logo (same style as NeoPlay): SVG with text converted to paths (Space Grotesk Bold)."""
import os
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, '../../premium-shop/assets/fonts/space-grotesk-var-latin.woff2')
OUT = os.path.join(HERE, 'out'); os.makedirs(OUT, exist_ok=True)

f = TTFont(FONT); f.flavor = None
f = instantiateVariableFont(f, {'wght': 700})
gs, cmap, upm, hmtx = f.getGlyphSet(), f.getBestCmap(), f['head'].unitsPerEm, f['hmtx']


def text_path(s, x, y, size, track=0):
    sc = size / upm; pen = SVGPathPen(gs); cx = 0
    for ch in s:
        g = cmap[ord(ch)]
        gs[g].draw(TransformPen(pen, (sc, 0, 0, -sc, x + cx, y)))
        cx += hmtx[g][0] * sc + track
    return pen.getCommands(), cx - track


V, C = '#7c5cff', '#00d4ff'
DEFS = f'''<defs>
<linearGradient id="sd-g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{V}"/><stop offset="1" stop-color="{C}"/></linearGradient>
<linearGradient id="sd-t" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="{V}"/><stop offset="1" stop-color="{C}"/></linearGradient>
</defs>'''

ICON = '''<path d="M60 4 L108 32 L108 88 L60 116 L12 88 L12 32 Z" fill="url(#sd-g)" stroke="url(#sd-g)" stroke-width="6" stroke-linejoin="round"/>
<path d="M80 41 C 73 33 45 31 42 46 C 39 61 81 57 78 74 C 75 90 45 89 38 80" fill="none" stroke="#fff" stroke-width="13" stroke-linecap="round" stroke-linejoin="round"/>
<circle cx="86" cy="86" r="6" fill="#fff"/>'''


def logo(dark_text):
    tx = 148
    word, w1 = text_path('Spiele', tx, 86, 74, -1)
    de, w2 = text_path('DE', tx + w1 + 4, 86, 74, -1)
    w = int(tx + w1 + 4 + w2 + 6)
    col = '#161b3d' if dark_text else '#ffffff'
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} 128" width="{w}" height="128">{DEFS}
<g transform="translate(0 4)">{ICON}</g>
<path d="{word}" fill="{col}"/><path d="{de}" fill="url(#sd-t)"/></svg>'''


open(f'{OUT}/spiele-logo.svg', 'w').write(logo(True))
open(f'{OUT}/spiele-logo-blanc.svg', 'w').write(logo(False))
open(f'{OUT}/spiele-icone.svg', 'w').write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" width="120" height="120">{DEFS}{ICON}</svg>')
print('ok')
