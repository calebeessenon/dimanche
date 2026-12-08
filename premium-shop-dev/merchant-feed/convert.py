"""Google Merchant Center feed -> WooCommerce product CSV (+ cleaned feed).

python3 convert.py FEED.csv OUT_DIR
Writes OUT_DIR/konsolen-produits-import.csv (WooCommerce importer) and
OUT_DIR/google-merchant-feed-corrige.csv (same feed, cleaned).
"""
import csv
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from translations import DE_FIX, DE_NAME_FIX, T  # noqa: E402
LANGS = ('fr', 'en', 'es')

SRC, OUT = sys.argv[1], sys.argv[2]
# Optional 3rd argument "de": German spelling (ß) for a shop in Germany.
GERMAN = len(sys.argv) > 3 and sys.argv[3] == 'de'
SWISS_TO_GERMAN = [(r'\bWeiss\b', 'Weiß'), (r'Roboter-Weiss', 'Roboter-Weiß'), (r'Leistungseinbussen', 'Leistungseinbußen'),
                   (r'Fahrspass', 'Fahrspaß'), (r'\bschliesse\b', 'schließe'), (r'\bgrosses\b', 'großes'), (r'\bgross\b', 'groß'),
                   (r'stosssicher', 'stoßsicher'), (r'\bStoss', 'Stoß'), (r'\bmassgeschneidert', 'maßgeschneidert'), (r'\bausserdem\b', 'außerdem')]


def spelling(text):
    if GERMAN:
        for a, b in SWISS_TO_GERMAN:
            text = re.sub(a, b, text)
    return text
rows = list(csv.reader(open(SRC, encoding='utf-8-sig')))
head = rows[0]
data = [r + [''] * (len(head) - len(r)) for r in rows[1:] if any(c.strip() for c in r)]
col = {k: head.index(k) for k in head if k != 'product_detail'}
details_idx = [i for i, k in enumerate(head) if k == 'product_detail']

BRANDS = {
    'Nintendo of Europe AG': 'Nintendo', 'Sony Europe B.V.': 'Sony', 'Trust International B.V.': 'Trust',
    'Microsoft Deutschland GmbH': 'Microsoft', 'Electronic Arts GmbH': 'Electronic Arts', 'Pixminds Distribution': 'Steelplay',
    'Belkin GmbH': 'Belkin', 'Deltaco Gaming': 'Deltaco',
}
# Google product taxonomy (check in Merchant Center): consoles, console accessories, video games.
GOOGLE_CAT = {'console': '1294', 'accessory': '1270', 'game': '1279'}


def get(r, k):
    return r[col[k]].strip()


def fix_decimal(text):
    # "6 /2\"" written for "6,2\"" by the export: restore the decimal comma.
    return re.sub(r'(\d) /(\d)', r'\1,\2', text)


def clean_description(text, pid):
    text = text.strip()
    text = re.sub(r'\s*' + re.escape(pid) + r'$', '', text).strip()
    if text.endswith('…'):
        body = text[:-1].rstrip()
        cut = max(body.rfind('. '), body.rfind('! '), body.rfind('? '))
        text = body[:cut + 1] if cut > 40 else body.rstrip(' ,;:') + '.'
    return text


def kind(r):
    title, ptype, desc = get(r, 'title').lower(), get(r, 'product_type').lower(), get(r, 'description').lower()
    accessory = re.search(r'schutz|etui|tasche|case|lade|netzteil|folie|karte|bundle für|halterung|lenkrad|joy-con|controller|laufwerk|fernbedienung|adapter|zubehör|griff', title)
    if 'spielkonsole' in ptype or (not accessory and re.search(r'^(microsoft xbox series [xs]|nintendo switch (lite|oled)\b)', title)):
        return 'console'
    if 'videospiel' in ptype or re.search(r' - nintendo switch|-spiel$|spiel$|ring fit adventure|\b(ps4|ps5|switch)\)?$', title) and not re.search(r'schutz|etui|tasche|case|lade|netzteil|folie|karte', title):
        return 'game'
    return 'accessory'


def category(r):
    ptype = get(r, 'product_type')
    platform = ptype.split('>')[0].strip() or 'Zubehör'
    if '>' in ptype:
        sub = ptype.split('>', 1)[1].strip()
        sub = {'Game Pad': 'Controller', 'Videospiel': 'Spiele', 'Spielkonsole': 'Konsolen', 'Tragbare Spielkonsole': 'Konsolen'}.get(sub, sub)
    else:
        sub = {'console': 'Konsolen', 'game': 'Spiele', 'accessory': 'Zubehör'}[kind(r)]
    return f'{platform} > {sub}'


def grams_to_kg(v):
    m = re.match(r'([\d.]+)\s*g$', v.strip())
    return f'{float(m.group(1)) / 1000:g}' if m else ''


def cm(v):
    m = re.match(r'([\d.]+)\s*cm$', v.strip())
    return m.group(1) if m else ''


def details(r):
    out = []
    for i in details_idx:
        v = fix_decimal(r[i].strip())
        parts = v.split(':')
        if len(parts) >= 3:
            out.append((parts[1].strip(), ':'.join(parts[2:]).strip()))
    return out


def price(v):
    m = re.match(r'([\d.]+)', v.strip())
    return m.group(1) if m else ''


os.makedirs(OUT, exist_ok=True)
MAXA = 6
header = ['Type', 'SKU', 'Name', 'Published', 'Visibility in catalog', 'Short description', 'Description', 'Tax status', 'In stock?',
          'Weight (kg)', 'Length (cm)', 'Width (cm)', 'Height (cm)', 'GTIN, UPC, EAN, or ISBN', 'Sale price', 'Regular price',
          'Categories', 'Brands', 'Images', 'Meta: _ps_mpn']
for n in range(1, MAXA + 1):
    header += [f'Attribute {n} name', f'Attribute {n} value(s)', f'Attribute {n} visible', f'Attribute {n} global']
# Product texts in the other languages of the shop (read by the theme).
for lang in LANGS:
    header += [f'Meta: _ps_name_{lang}', f'Meta: _ps_short_{lang}', f'Meta: _ps_desc_{lang}']
missing = [get(r, 'id') for r in data if get(r, 'id') not in T]
if missing:
    sys.exit('No translation for: ' + ', '.join(missing))

with open(os.path.join(OUT, 'spiele-de-produits-import.csv' if GERMAN else 'konsolen-produits-import.csv'), 'w', newline='', encoding='utf-8') as f:
    w = csv.writer(f)
    w.writerow(header)
    for r in data:
        pid = get(r, 'id')
        desc = fix_decimal(clean_description(get(r, 'description'), pid))
        short = desc.split('. ')[0].rstrip('.') + '.' if desc else ''
        if pid in DE_FIX:
            short, rest = DE_FIX[pid]
            desc = (short + ' ' + rest).strip()
        attrs = []
        if get(r, 'color'):
            attrs.append(('Farbe', get(r, 'color')))
        for name, value in details(r):
            if name not in [a[0] for a in attrs]:
                attrs.append((name.replace('Garantiedauer', 'Garantie'), value))
        row = ['simple', pid, DE_NAME_FIX.get(pid, fix_decimal(get(r, 'title'))), 1, 'visible', short, f'<p>{desc}</p>', 'taxable',
               1 if get(r, 'availability') == 'in stock' else 0,
               grams_to_kg(get(r, 'shipping_weight') or get(r, 'product_weight')),
               cm(get(r, 'shipping_length')), cm(get(r, 'shipping_width')), cm(get(r, 'shipping_height')),
               get(r, 'gtin'), price(get(r, 'sale_price')), price(get(r, 'price')), category(r),
               BRANDS.get(get(r, 'brand'), get(r, 'brand')), get(r, 'image_link'), get(r, 'mpn')]
        for n in range(MAXA):
            if n < len(attrs):
                # " / " separates several values only for colours and connections.
                # Elsewhere it is part of the text ("1920 × 1080 / 120 Hz"): written
                # "1920 × 1080, 120 Hz" with the comma escaped, as WooCommerce splits
                # values on unescaped commas and the resolution became two values.
                name, value = attrs[n]
                if name in ('Farbe', 'Konnektivität'):
                    v = ', '.join(p.replace(',', '\\,') for p in value.split(' / '))
                else:
                    v = value.replace(' / ', ', ').replace(',', '\\,')
                row += [name, v, 1, 0]
            else:
                row += ['', '', '', '']
        row = [spelling(c) if isinstance(c, str) and not c.startswith('http') else c for c in row]
        for lang in LANGS:
            name, tshort, rest = T[pid][lang]
            row += [name, tshort, '<p>' + (tshort + ' ' + rest).strip() + '</p>']
        w.writerow(row)

if GERMAN:
    sys.exit(0)

# Cleaned Merchant feed: brand names, product category, complete sentences, decimal commas.
with open(os.path.join(OUT, 'google-merchant-feed-corrige.csv'), 'w', newline='', encoding='utf-8') as f:
    w = csv.writer(f)
    w.writerow(head)
    for r in data:
        r = list(r)
        pid = get(r, 'id')
        r[col['description']] = fix_decimal(clean_description(get(r, 'description'), pid))
        r[col['title']] = fix_decimal(get(r, 'title'))
        r[col['brand']] = BRANDS.get(get(r, 'brand'), get(r, 'brand'))
        r[col['google_product_category']] = GOOGLE_CAT[kind(r)]
        r[col['product_type']] = category(r)
        if not get(r, 'gtin'):
            r[col['identifier_exists']] = 'yes' if get(r, 'mpn') else 'no'
        for i in details_idx:
            r[i] = fix_decimal(r[i])
        w.writerow(r)
print(len(data), 'products')
