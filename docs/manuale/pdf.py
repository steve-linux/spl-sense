"""Genera docs/SPL-Sense-manuale.pdf da docs/manuale.md.

pip install markdown-it-py pypdf playwright && playwright install chromium
python3 docs/manuale/pdf.py

La variabile CHROMIUM può indicare un browser già installato.
"""

import os
import re
import tempfile
from pathlib import Path

from markdown_it import MarkdownIt
from playwright.sync_api import sync_playwright
from pypdf import PdfReader, PdfWriter

DOCS = Path(__file__).resolve().parent.parent
SOURCE = DOCS / "manuale.md"
OUTPUT = DOCS / "SPL-Sense-manuale.pdf"

STYLE = """
@font-face { font-family: Barlow; src: url(../site/fonts/barlow-latin-400-normal.woff2); }
@font-face { font-family: Barlow; font-weight: 600; src: url(../site/fonts/barlow-latin-600-normal.woff2); }
* { box-sizing: border-box; }
body { margin: 0; font: 10.5pt/1.5 Barlow, sans-serif; color: #141d1e; }
h1, h2, h3 { line-height: 1.2; font-weight: 600; break-after: avoid; }
h1 { display: flex; align-items: center; gap: 6mm; font-size: 27pt; margin: 0 0 10pt; }
h1 img { width: 18mm; }
h2 { font-size: 19pt; margin: 0 0 12pt; color: #00695e; break-before: page; clear: both; }
#indice { break-before: auto; margin-top: 14pt; }
h3 { font-size: 13.5pt; margin: 18pt 0 6pt; }
p { margin: 0 0 8pt; orphans: 3; widows: 3; }
ul, ol { margin: 0 0 8pt; padding-left: 16pt; }
li { margin-bottom: 2.5pt; break-inside: avoid; }
strong { font-weight: 600; }
a { color: #00695e; text-decoration: none; }
hr { display: none; }
code { font: 9pt "DejaVu Sans Mono", monospace; }
pre { background: #eaf2f2; padding: 8pt 10pt; break-inside: avoid; }
table { width: 100%; border-collapse: collapse; margin: 3pt 0 8pt; font-size: 9.5pt; line-height: 1.4; }
th, td { text-align: left; vertical-align: top; padding: 4.5pt 6pt; border-bottom: .5pt solid #cbd8d8; }
th { font-weight: 600; background: #eaf2f2; }
th:empty { display: none; }
tr { break-inside: avoid; }
td:first-child { min-width: 30mm; }
img { display: block; max-width: 100%; }
/* Le schermate stanno a destra e il testo che le spiega scorre accanto. */
body > img { float: right; width: 48mm; margin: 2pt 0 10pt 8mm; border-radius: 2mm; border: .5pt solid #cbd8d8; }
body > img[src*=storico] { width: 68mm; }
body > img[src$="foto.webp"] { width: 80mm; }
body > img[src*=rapporto] { width: 74mm; border: .5pt solid #cbd8d8; }
h3 { clear: both; }
#misurare-in-cinque-passi { clear: none; }
/* Sezioni che altrimenti si spezzerebbero o perderebbero la loro schermata. */
#le-sei-visualizzazioni, #dose-ed-esposizione, #spettro-fft, #scrivendo-il-livello, #taratura-automatica,
#verificare-il-risultato, #correggere-per-bande, #scattare-una-foto, #rapporto-pdf, #generatore-di-segnali, #piantina,
#confrontare-due-misure, #differenza-tra-regia-e-pubblico, #tempo-di-riverbero,
#giorno-e-notte, #aggiungere-casse-palco-e-oggetti { break-before: page; margin-top: 0; }
/* La frase che introduce una tabella resta con la tabella. */
p:has(+ .table) { break-after: avoid; }
.table { display: flow-root; break-inside: avoid; }
[id="13-glossario"] ~ .table td { padding-top: 3.2pt; padding-bottom: 3.2pt; }
.table:has(img) table { table-layout: fixed; }
td img { width: 100%; margin-bottom: 3pt; }
blockquote { display: flow-root; margin: 8pt 0 12pt; padding: 8pt 12pt; background: #eaf2f2; break-inside: avoid; }
blockquote.warning, blockquote.important { background: #fdf0dc; }
blockquote p { margin: 0; }
.toc { list-style: none; counter-reset: chapter; padding: 0; columns: 2; column-gap: 9mm; font-size: 8.5pt; line-height: 1.17; }
.toc ul { list-style: none; padding-left: 10pt; margin: 0.5pt 0 3pt; }
.toc li { margin-bottom: 0.5pt; }
.toc > li { counter-increment: chapter; }
.toc > li > a { font-weight: 600; }
.toc > li > a > span:first-child::before { content: counter(chapter) ". "; }
.toc a { display: flex; justify-content: space-between; gap: 6pt; color: inherit; }
"""

FOOTER = """<div style="width:100%;padding:0 18mm;font:8pt sans-serif;color:#5a696b;display:flex;justify-content:space-between">
<span>Manuale d'uso di SPL Sense</span><span class="pageNumber"></span></div>"""


def slug(title):
    """Lo stesso identificatore che GitHub assegna ai titoli."""
    return re.sub(r"[^\w\- ]", "", title.strip().lower()).replace(" ", "-")


def page_html(pages):
    """Il manuale in HTML; `pages` associa ogni sezione al suo numero di pagina."""
    text = SOURCE.read_text(encoding="utf-8")
    # Nel PDF non servono il link al PDF stesso né le frasi e i link pensati per la pagina web.
    text = re.sub(r"^\*\*\[Scarica il manuale in PDF\].*\n", "", text, flags=re.M)
    text = re.sub(r"^\[↑ Torna all'indice\].*\n", "", text, flags=re.M)
    text = text.replace(", e a fine capitolo trovi il link per tornare qui", "")
    md = MarkdownIt("commonmark", {"html": True}).enable("table")
    tokens = md.parse(text)
    for heading, inline in zip(tokens, tokens[1:]):
        if heading.type == "heading_open":
            heading.attrSet("id", slug(inline.content))
    html = md.renderer.render(tokens, md.options, {})

    html = re.sub(
        r"<blockquote>\s*<p>\[!(\w+)\]\s*",
        lambda m: f'<blockquote class="{m[1].lower()}"><p>', html,
    )
    html = re.sub(r'(<h1[^>]*>)', r'\1<img src="icona/icona-512.png" alt="">', html, count=1)
    html = html.replace("<table>", '<div class="table"><table>').replace("</table>", "</table></div>")
    start = html.index("<ol>", html.index('id="indice"'))
    end = html.index("<hr", start)
    toc = html[start:end].replace("<ol>", '<ol class="toc">', 1)
    toc = re.sub(
        r'<a href="#([^"]+)">(.*?)</a>',
        lambda m: f'<a href="#{m[1]}"><span>{m[2]}</span><span>{pages.get(m[1], "00")}</span></a>', toc,
    )
    html = html[:start] + toc + html[end:]
    return (
        '<!doctype html><html lang="it"><meta charset="utf-8"><title>Manuale d\'uso di SPL Sense</title>'
        f"<style>{STYLE}</style><body>{html}</body></html>"
    )


def print_pdf(browser, html, target):
    # Il file sta in docs, così i percorsi relativi delle immagini restano validi.
    with tempfile.NamedTemporaryFile("w", suffix=".html", dir=DOCS, encoding="utf-8") as file:
        file.write(html)
        file.flush()
        page = browser.new_page()
        page.goto(Path(file.name).as_uri())
        page.evaluate("document.fonts.ready")
        page.pdf(
            path=target, format="A4", print_background=True, outline=True, tagged=True,
            display_header_footer=True, header_template="<span></span>", footer_template=FOOTER,
            margin={"top": "18mm", "bottom": "20mm", "left": "18mm", "right": "18mm"},
        )
        page.close()


def section_pages(path):
    reader = PdfReader(path)
    return {
        name.lstrip("/"): reader.get_destination_page_number(destination) + 1
        for name, destination in reader.named_destinations.items()
    }


def main():
    with tempfile.TemporaryDirectory() as folder, sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=os.environ.get("CHROMIUM"))
        draft = Path(folder) / "manuale.pdf"
        # Il primo passaggio serve a sapere a che pagina finisce ogni sezione.
        print_pdf(browser, page_html({}), draft)
        pages = section_pages(draft)
        print_pdf(browser, page_html(pages), draft)
        assert section_pages(draft) == pages, "i numeri di pagina hanno spostato il testo"
        browser.close()
        writer = PdfWriter(clone_from=draft)
        writer.add_metadata({"/Title": "Manuale d'uso di SPL Sense", "/Author": "SPL Sense"})
        writer.write(OUTPUT)
    print(f"{OUTPUT.name}: {len(PdfReader(OUTPUT).pages)} pagine, {OUTPUT.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
