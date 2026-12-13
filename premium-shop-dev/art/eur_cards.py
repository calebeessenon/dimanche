"""Euro versions of the gift card pictures (spiele-de.shop): <name>-eur.svg.

python3 eur_cards.py SVG_OUT_DIR  -> render with render.js
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from gaming_art import gift_card  # noqa: E402
from views import card_views  # noqa: E402

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
CARDS = {
    # main picture, sku, colours
    'giftcard-blue': ('gm-gc-psn50', ('#1d4ed8', '#60a5fa', '#3b82f6')),
    'giftcard-red': ('gm-gc-eshop50', ('#dc2626', '#fca5a5', '#ff4b45')),
}


def svg(body):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1000 1000" width="1000" height="1000">{body}</svg>'


for main, (sku, (c1, c2, hue)) in CARDS.items():
    open(f'{OUT}/{main}-eur.svg', 'w').write(svg(gift_card(c1, c2, hue, '50 €')))
    for n, body in enumerate(card_views(c1, c2, hue, '50 €'), start=2):
        open(f'{OUT}/{sku}-view-{n}-eur.svg', 'w').write(svg(body))
print('ok')
