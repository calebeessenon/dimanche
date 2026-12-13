# -*- coding: utf-8 -*-
"""Graphics-card Merchant feed -> WooCommerce CSV for the gaming shop (EUR).

python3 gpu.py FEED.csv OUT.csv
Same columns as convert.py (German main texts + Meta: _ps_name/_short/_desc
in fr, en, es read by the theme), category "Grafikkarten", brand, GTIN,
regular/sale price, image, attributes (graphics processor, memory, warranty).
"""
import csv
import re
import sys

SRC, OUT = sys.argv[1], sys.argv[2]
LANGS = ('fr', 'en', 'es')

# id: {lang: (name, short description, rest of the description)}
T = {
    'GCMC-430': {
        'fr': ('MSI GeForce RTX 5060 8G Ventus 2X OC V1, 8 Go GDDR7', 'NVIDIA GeForce RTX 5060 avec 8 Go de GDDR7, fréquences de base et boost de 2 280/2 535 MHz et design compact à deux ventilateurs : l’entrée dans la série RTX 50.', ''),
        'en': ('MSI GeForce RTX 5060 8G Ventus 2X OC V1, 8GB GDDR7', 'NVIDIA GeForce RTX 5060 with 8 GB GDDR7, 2,280/2,535 MHz base/boost clock and a compact dual-fan design: your entry into the RTX 50 series.', ''),
        'es': ('MSI GeForce RTX 5060 8G Ventus 2X OC V1, 8 GB GDDR7', 'NVIDIA GeForce RTX 5060 con 8 GB GDDR7, frecuencias base/boost de 2.280/2.535 MHz y diseño compacto de doble ventilador: la entrada a la serie RTX 50.', ''),
    },
    'GCGW-154': {
        'fr': ('Gainward GeForce RTX 5060 Ghost, 8 Go GDDR7', 'NVIDIA GeForce RTX 5060 avec 8 Go de GDDR7, fréquences de base et boost de 2 280/2 497 MHz et design fin à deux ventilateurs.', ''),
        'en': ('Gainward GeForce RTX 5060 Ghost, 8GB GDDR7', 'NVIDIA GeForce RTX 5060 with 8 GB GDDR7, 2,280/2,497 MHz base/boost clock and a slim dual-fan design.', ''),
        'es': ('Gainward GeForce RTX 5060 Ghost, 8 GB GDDR7', 'NVIDIA GeForce RTX 5060 con 8 GB GDDR7, frecuencias base/boost de 2.280/2.497 MHz y diseño delgado de doble ventilador.', ''),
    },
    'GCMC-408': {
        'fr': ('MSI GeForce RTX 5070 12G Gaming Trio OC, 12 Go GDDR7', 'NVIDIA GeForce RTX 5070 avec 12 Go de GDDR7, fréquences de base et boost de 2 325/2 625 MHz et refroidissement à trois ventilateurs avec éclairage RGB.', ''),
        'en': ('MSI GeForce RTX 5070 12G Gaming Trio OC, 12GB GDDR7', 'NVIDIA GeForce RTX 5070 with 12 GB GDDR7, 2,325/2,625 MHz base/boost clock and triple-fan cooling with RGB lighting.', ''),
        'es': ('MSI GeForce RTX 5070 12G Gaming Trio OC, 12 GB GDDR7', 'NVIDIA GeForce RTX 5070 con 12 GB GDDR7, frecuencias base/boost de 2.325/2.625 MHz y refrigeración de triple ventilador con iluminación RGB.', ''),
    },
    'GCGW-148': {
        'fr': ('Gainward GeForce RTX 5070 Python III OC, 12 Go GDDR7', 'NVIDIA GeForce RTX 5070 avec 12 Go de GDDR7, fréquences de base et boost de 2 325/2 542 MHz et refroidissement à trois ventilateurs avec éclairage RGB.', ''),
        'en': ('Gainward GeForce RTX 5070 Python III OC, 12GB GDDR7', 'NVIDIA GeForce RTX 5070 with 12 GB GDDR7, 2,325/2,542 MHz base/boost clock and triple-fan cooling with RGB lighting.', ''),
        'es': ('Gainward GeForce RTX 5070 Python III OC, 12 GB GDDR7', 'NVIDIA GeForce RTX 5070 con 12 GB GDDR7, frecuencias base/boost de 2.325/2.542 MHz y refrigeración de triple ventilador con iluminación RGB.', ''),
    },
    'GCMC-407': {
        'fr': ('MSI GeForce RTX 5070 Ti Ventus 3X OC, 16 Go GDDR7', 'NVIDIA GeForce RTX 5070 Ti avec 16 Go de GDDR7, fréquences de base et boost de 2 300/2 482 MHz et refroidissement à trois ventilateurs : le haut de gamme pour le WQHD et la 4K.', ''),
        'en': ('MSI GeForce RTX 5070 Ti Ventus 3X OC, 16GB GDDR7', 'NVIDIA GeForce RTX 5070 Ti with 16 GB GDDR7, 2,300/2,482 MHz base/boost clock and triple-fan cooling: high-end performance for WQHD and 4K.', ''),
        'es': ('MSI GeForce RTX 5070 Ti Ventus 3X OC, 16 GB GDDR7', 'NVIDIA GeForce RTX 5070 Ti con 16 GB GDDR7, frecuencias base/boost de 2.300/2.482 MHz y refrigeración de triple ventilador: gama alta para WQHD y 4K.', ''),
    },
    'GCMC-429': {
        'fr': ('MSI GeForce RTX 5080 16G Ventus 3X OC Black, 16 Go GDDR7', 'NVIDIA GeForce RTX 5080 avec 16 Go de GDDR7, fréquences de base et boost de 2 295/2 640 MHz et refroidissement à trois ventilateurs : le très haut de gamme pour jouer en 4K.', ''),
        'en': ('MSI GeForce RTX 5080 16G Ventus 3X OC Black, 16GB GDDR7', 'NVIDIA GeForce RTX 5080 with 16 GB GDDR7, 2,295/2,640 MHz base/boost clock and triple-fan cooling: top-class performance for 4K gaming.', ''),
        'es': ('MSI GeForce RTX 5080 16G Ventus 3X OC Black, 16 GB GDDR7', 'NVIDIA GeForce RTX 5080 con 16 GB GDDR7, frecuencias base/boost de 2.295/2.640 MHz y refrigeración de triple ventilador: la gama superior para jugar en 4K.', ''),
    },
    'GCAS-668': {
        'fr': ('ASUS Prime GeForce RTX 5060 Ti OC Edition, 16 Go GDDR7', 'NVIDIA GeForce RTX 5060 Ti avec 16 Go de GDDR7, fréquences de base et boost de 2 407/2 647 MHz et refroidissement à trois ventilateurs : pour jouer de façon fluide en WQHD.', ''),
        'en': ('ASUS Prime GeForce RTX 5060 Ti OC Edition, 16GB GDDR7', 'NVIDIA GeForce RTX 5060 Ti with 16 GB GDDR7, 2,407/2,647 MHz base/boost clock and triple-fan cooling: for smooth WQHD gaming.', ''),
        'es': ('ASUS Prime GeForce RTX 5060 Ti OC Edition, 16 GB GDDR7', 'NVIDIA GeForce RTX 5060 Ti con 16 GB GDDR7, frecuencias base/boost de 2.407/2.647 MHz y refrigeración de triple ventilador: para jugar con fluidez en WQHD.', ''),
    },
    'GCGB-609': {
        'fr': ('Gigabyte Radeon RX 9060 XT Gaming OC 8G, 8 Go GDDR6', 'AMD Radeon RX 9060 XT avec 8 Go de GDDR6, fréquence jeu/boost de 3 320 MHz, 32 Mo d’Infinity Cache et refroidissement à trois ventilateurs.', ''),
        'en': ('Gigabyte Radeon RX 9060 XT Gaming OC 8G, 8GB GDDR6', 'AMD Radeon RX 9060 XT with 8 GB GDDR6, 3,320 MHz game/boost clock, 32 MB Infinity Cache and triple-fan cooling.', ''),
        'es': ('Gigabyte Radeon RX 9060 XT Gaming OC 8G, 8 GB GDDR6', 'AMD Radeon RX 9060 XT con 8 GB GDDR6, frecuencia de juego/boost de 3.320 MHz, 32 MB de Infinity Cache y refrigeración de triple ventilador.', ''),
    },
}


def price(v):
    m = re.match(r'([\d.]+)', (v or '').strip())
    return m.group(1) if m else ''


def chip(title):
    m = re.search(r'((?:GeForce RTX|Radeon RX) \d{4}(?: (?:Ti|XT))?)', title)
    if not m:
        return ''
    return ('NVIDIA ' if 'GeForce' in m.group(1) else 'AMD ') + m.group(1)


def memory(title):
    m = re.search(r'(\d+) GB (GDDR\d\w?)', title)
    return f'{m.group(1)} GB {m.group(2)}' if m else ''


rows = list(csv.reader(open(SRC, encoding='utf-8-sig')))
head = rows[0]
data = [r + [''] * (len(head) - len(r)) for r in rows[1:] if any(c.strip() for c in r)]
col = {k: head.index(k) for k in head if k != 'product_detail'}
details = [i for i, k in enumerate(head) if k == 'product_detail']


def get(r, k):
    return r[col[k]].strip()


missing = [get(r, 'id') for r in data if get(r, 'id') not in T]
if missing:
    sys.exit('No translation for: ' + ', '.join(missing))

header = ['Type', 'SKU', 'Name', 'Published', 'Visibility in catalog', 'Short description', 'Description', 'Tax status', 'In stock?',
          'GTIN, UPC, EAN, or ISBN', 'Sale price', 'Regular price', 'Categories', 'Brands', 'Images', 'Meta: _ps_mpn']
for n in range(1, 4):
    header += [f'Attribute {n} name', f'Attribute {n} value(s)', f'Attribute {n} visible', f'Attribute {n} global']
for lang in LANGS:
    header += [f'Meta: _ps_name_{lang}', f'Meta: _ps_short_{lang}', f'Meta: _ps_desc_{lang}']

with open(OUT, 'w', newline='', encoding='utf-8') as f:
    w = csv.writer(f)
    w.writerow(header)
    for r in data:
        pid, title, brand = get(r, 'id'), get(r, 'title'), get(r, 'brand')
        # The feed title has no brand ("GeForce RTX 5060 Ghost…"): the shop name has it.
        name = title if title.lower().startswith(brand.lower()) else f'{brand} {title}'
        desc = get(r, 'description')
        regular, sale = price(get(r, 'price')), price(get(r, 'sale_price'))
        if sale and regular and float(sale) >= float(regular):
            sale = ''
        warranty = ''
        for i in details:
            parts = r[i].split(':')
            if len(parts) >= 3 and parts[0] == 'Garantie':
                warranty = parts[2].strip()
        attrs = [('Grafikprozessor', chip(title)), ('Grafikspeicher', memory(title)), ('Garantie', warranty)]
        row = ['simple', pid, name, 1, 'visible', desc, f'<p>{desc}</p>', 'taxable',
               1 if get(r, 'availability') == 'in stock' else 0,
               get(r, 'gtin'), sale, regular, get(r, 'product_type') or 'Grafikkarten', brand,
               get(r, 'image_link'), get(r, 'mpn')]
        for a_name, a_value in attrs:
            row += [a_name, a_value.replace(',', '\\,'), 1, 0] if a_value else ['', '', '', '']
        for lang in LANGS:
            n, s, rest = T[pid][lang]
            row += [n, s, '<p>' + (s + ' ' + rest).strip() + '</p>']
        w.writerow(row)
print(len(data), 'products ->', OUT)
