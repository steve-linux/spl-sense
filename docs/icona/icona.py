"""Genera le risorse dell'icona: python3 docs/icona/icona.py (dalla radice del progetto)."""

# Misure prese dal disegno originale di 1024 px: centro x, estremi y, larghezza delle barre.
BARS = [(254, 456, 569), (340, 407, 617), (426, 356, 668), (512, 264, 760),
        (598, 356, 668), (684, 407, 617), (770, 456, 569)]
WIDTH = 44
TOP, BOTTOM, BACKGROUND = "#04F0FD", "#02CDFA", "#060D1F"
GLOW = [36, 30, 24, 18, 12, 6]  # px oltre il bordo della barra, uno strato per valore
GLOW_ALPHA = 0.026
# Il punto più lontano dal centro tocca il cerchio di 66 dp che Android non taglia mai.
SCALE = 33 / 282.3


def at(value):
    return round(54 + (value - 512) * SCALE, 3)


def path(x, top, bottom):
    return f"M{at(x)},{at(top + WIDTH / 2)}V{at(bottom - WIDTH / 2)}"


all_bars = "".join(path(*bar) for bar in BARS)
stroke = round(WIDTH * SCALE, 3)
glows = [round((WIDTH + 2 * g) * SCALE, 3) for g in GLOW]

HEAD = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Generato da docs/icona/icona.py -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"%s
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
'''


def plain(width, color, alpha=None):
    extra = f'\n        android:strokeAlpha="{alpha}"' if alpha else ""
    return f'''    <path
        android:pathData="{all_bars}"
        android:strokeWidth="{width}"
        android:strokeColor="{color}"{extra}
        android:strokeLineCap="round" />
'''


def gradient(bar):
    x, top, bottom = bar
    return f'''    <path
        android:pathData="{path(*bar)}"
        android:strokeWidth="{stroke}"
        android:strokeLineCap="round">
        <aapt:attr name="android:strokeColor">
            <gradient
                android:startX="{at(x)}"
                android:startY="{at(top)}"
                android:endX="{at(x)}"
                android:endY="{at(bottom)}"
                android:startColor="{TOP}"
                android:endColor="{BOTTOM}"
                android:type="linear" />
        </aapt:attr>
    </path>
'''


def write(name, text):
    with open(name, "w") as out:
        out.write(text)


res = "app/src/main/res/drawable/"
write(res + "ic_launcher_foreground.xml",
      HEAD % '\n    xmlns:aapt="http://schemas.android.com/aapt"'
      + "".join(plain(width, BOTTOM, GLOW_ALPHA) for width in glows)
      + "".join(map(gradient, BARS)) + "</vector>\n")
write(res + "ic_launcher_monochrome.xml", HEAD % "" + plain(stroke, "#FFFFFF") + "</vector>\n")

# Per sito e pagina GitHub: la parte visibile dell'icona, 72 dp su 108.
defs = "".join(
    f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="{at(t)}" y2="{at(b)}">'
    f'<stop stop-color="{TOP}"/><stop offset="1" stop-color="{BOTTOM}"/></linearGradient>'
    for i, (_, t, b) in enumerate(BARS))
art = "".join(f'<path d="{all_bars}" stroke="{BOTTOM}" stroke-opacity="{GLOW_ALPHA}" stroke-width="{w}"/>' for w in glows)
art += "".join(f'<path d="{path(*bar)}" stroke="url(#g{i})" stroke-width="{stroke}"/>' for i, bar in enumerate(BARS))
for name, radius in (("icona-quadrata", 0), ("icona", 16)):
    write(f"docs/icona/{name}.svg",
          f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72"><defs>{defs}</defs>'
          f'<rect x="18" y="18" width="72" height="72" rx="{radius}" fill="{BACKGROUND}"/>'
          f'<g fill="none" stroke-linecap="round">{art}</g></svg>\n')
