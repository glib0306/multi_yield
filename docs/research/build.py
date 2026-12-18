"""Builds PHDthesis.pdf and SCIjournal.pdf (repository root) from the HTML sources in docs/research.

    python docs/research/build.py            # charts, diagrams, both documents
    python docs/research/build.py thesis     # one document

Markup understood in the sources:
    <h1>, <h2>, <h3>               numbered automatically (thesis: per chapter; paper: sections)
    <figure id="fig-x">            numbered; {fig:x} becomes "Figure 4.2" (paper: "Fig. 3")
    <table id="tab-x">             numbered via its <caption>; {tab:x} becomes "Table 4.1"
    {cite:a,b} / {citet:a}         (Allen et al., 1998; Otsu, 1979) / Allen et al. (1998)
Page numbers in the contents and lists come from a first render, read back with PyMuPDF.
"""
import os
import re
import subprocess
import sys

import fitz  # PyMuPDF

from bib import BIB

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
EDGE = next(p for p in (r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
                        r'C:\Program Files\Microsoft\Edge\Application\msedge.exe') if os.path.exists(p))


def cite_label(key, narrative=False):
    a, y = BIB[key]['short'], BIB[key]['year']
    return f'{a} ({y})' if narrative else f'{a}, {y}'


def render(html_path, pdf_path):
    subprocess.run([EDGE, '--headless=new', '--disable-gpu', '--no-pdf-header-footer', '--run-all-compositor-stages-before-draw',
                    '--virtual-time-budget=4000', f'--print-to-pdf={pdf_path}', 'file:///' + html_path.replace('\\', '/')],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


class Doc:
    def __init__(self, kind):
        self.kind = kind  # 'thesis' or 'paper'
        self.cited = []
        self.heads = []   # (level, number, title, token)
        self.figs = []    # (number, caption, token)
        self.tabs = []

    def cite(self, m):
        narrative = m.group(1) == 'citet'
        keys = [k.strip() for k in m.group(2).split(',')]
        for k in keys:
            if k not in BIB:
                raise KeyError('unknown citation ' + k)
            if k not in self.cited:
                self.cited.append(k)
        if narrative:
            return '; '.join(f'<a class="cit" href="#ref-{k}">{cite_label(k, True)}</a>' for k in keys)
        return '(' + '; '.join(f'<a class="cit" href="#ref-{k}">{cite_label(k)}</a>' for k in keys) + ')'

    def number(self, html):
        """Numbers headings, figures and tables in document order and resolves cross-references."""
        out, refs = [], {}
        ch = 0
        sec = [0, 0, 0]
        figc = tabc = 0
        appendix = False
        pos = 0
        pat = re.compile(r'<(h1|h2|h3)([^>]*)>(.*?)</\1>|<figure([^>]*)>|<caption>|<div class="appendix-start"></div>', re.S)
        for m in pat.finditer(html):
            out.append(html[pos:m.start()])
            pos = m.end()
            tok = f'@@T{len(self.heads) + len(self.figs) + len(self.tabs)}@@'
            if m.group(0) == '<div class="appendix-start"></div>':
                appendix = True
                ch = 0
                out.append(m.group(0))
                continue
            if m.group(1):
                tag, attrs, title = m.group(1), m.group(2), m.group(3)
                plain = 'nonum' in attrs
                if tag == 'h1':
                    if not plain:
                        ch += 1
                        sec = [ch, 0, 0]
                        if self.kind == 'thesis':
                            figc = tabc = 0
                    num = '' if plain else (chr(64 + ch) if appendix else str(ch))
                    self.heads.append((1, num, re.sub('<[^>]+>', '', title), tok))
                    label = '' if plain else (f'<span class="chnum">{"Appendix " if appendix else ("Chapter " if self.kind == "thesis" else "")}{num}</span>'
                                              if self.kind == 'thesis' else f'<span class="secnum">{num}</span>')
                    out.append(f'<h1{attrs}>{label}<span class="tok">{tok}</span>{title}</h1>')
                    continue
                if plain:
                    out.append(m.group(0))
                    continue
                lead = chr(64 + sec[0]) if appendix else str(sec[0])
                if tag == 'h2':
                    sec[1] += 1
                    sec[2] = 0
                    num = f'{lead}.{sec[1]}'
                    lvl = 2
                else:
                    sec[2] += 1
                    num = f'{lead}.{sec[1]}.{sec[2]}'
                    lvl = 3
                self.heads.append((lvl, num, re.sub('<[^>]+>', '', title), tok))
                idm = re.search(r'id="([^"]+)"', attrs)
                if idm:
                    refs['sec:' + idm.group(1)] = num
                out.append(f'<{tag}{attrs}><span class="secnum">{num}</span><span class="tok">{tok}</span>{title}</{tag}>')
            elif m.group(0).startswith('<figure'):
                figc += 1
                lead = (chr(64 + ch) if appendix else str(ch)) if self.kind == 'thesis' else ''
                num = f'{lead}.{figc}' if self.kind == 'thesis' else str(figc)
                idm = re.search(r'id="fig-([^"]+)"', m.group(4) or '')
                if idm:
                    refs['fig:' + idm.group(1)] = num
                cap = re.search(r'<figcaption>(.*?)</figcaption>', html[pos:], re.S).group(1)
                short = re.search(r'data-short="([^"]+)"', m.group(4) or '')
                self.figs.append((num, short.group(1) if short else re.sub('<[^>]+>', '', cap).split('. ')[0], tok))
                out.append(m.group(0) + f'<span class="tok">{tok}</span>')
            else:  # <caption>
                tabc += 1
                lead = (chr(64 + ch) if appendix else str(ch)) if self.kind == 'thesis' else ''
                num = f'{lead}.{tabc}' if self.kind == 'thesis' else str(tabc)
                before = html[:m.start()]
                tid = re.findall(r'<table[^>]*id="tab-([^"]+)"', before[before.rfind('<table'):])
                if tid:
                    refs['tab:' + tid[0]] = num
                cap = re.search(r'(.*?)</caption>', html[pos:], re.S).group(1)
                self.tabs.append((num, re.sub('<[^>]+>', '', cap).split('. ')[0], tok))
                out.append(f'<caption><span class="tok">{tok}</span><b>Table {num}.</b> ')
        out.append(html[pos:])
        html = ''.join(out)
        fig_word = 'Figure' if self.kind == 'thesis' else 'Fig.'
        nums = iter([f[0] for f in self.figs])
        html = re.sub('<figcaption>', lambda _: f'<figcaption><b>{fig_word} {next(nums)}.</b> ', html)

        def xref(m):
            kind, key = m.group(1), m.group(2)
            k = f'{kind}:{key}'
            if k not in refs:
                raise KeyError('unknown reference ' + k)
            word = {'fig': fig_word, 'tab': 'Table', 'sec': 'Section'}[kind]
            return f'{word} {refs[k]}'
        return re.sub(r'\{(fig|tab|sec):([a-z0-9\-]+)\}', xref, html)

    def references(self):
        items = sorted(self.cited, key=lambda k: (BIB[k]['sort'], BIB[k]['year']))
        return '<ol class="refs">' + ''.join(f'<li id="ref-{k}">{BIB[k]["text"]}</li>' for k in items) + '</ol>'


def page_map(pdf):
    """Token -> page number (1-based) from the first render."""
    found = {}
    with fitz.open(pdf) as d:
        for i, p in enumerate(d):
            for t in re.findall(r'@@T\d+@@', p.get_text()):
                found.setdefault(t, i + 1)
    return found


def build(kind):
    src = os.path.join(HERE, kind)
    parts = sorted(f for f in os.listdir(src) if f.endswith('.html') and not f.startswith('_'))
    body = '\n'.join(open(os.path.join(src, f), encoding='utf-8').read() for f in parts)
    shell = open(os.path.join(src, '_shell.html'), encoding='utf-8').read()
    doc = Doc(kind)
    body = re.sub(r'\{(cite|citet):([a-z0-9_,\s]+)\}', doc.cite, body)
    body = doc.number(body)
    body = body.replace('<!--REFERENCES-->', doc.references())
    out_name = {'thesis': 'PHDthesis.pdf', 'paper': 'SCIjournal.pdf'}[kind]
    html_path = os.path.join(HERE, f'{kind}.build.html')
    pdf_path = os.path.join(ROOT, out_name)

    def lists(pages):
        def pg(tok):
            return str(pages.get(tok, '000'))
        toc = ''.join(f'<div class="toc l{lvl}"><span class="n">{num}</span><span class="t">{t}</span><span class="p">{pg(tok)}</span></div>'
                      for lvl, num, t, tok in doc.heads if lvl <= (2 if kind == 'thesis' else 1) and t not in ('Contents',))
        lof = ''.join(f'<div class="toc l2"><span class="n">{n}</span><span class="t">{c}</span><span class="p">{pg(tok)}</span></div>' for n, c, tok in doc.figs)
        lot = ''.join(f'<div class="toc l2"><span class="n">{n}</span><span class="t">{c}</span><span class="p">{pg(tok)}</span></div>' for n, c, tok in doc.tabs)
        return body.replace('<!--TOC-->', toc).replace('<!--LOF-->', lof).replace('<!--LOT-->', lot)

    for attempt in range(3):
        pages = page_map(pdf_path) if attempt else {}
        html = shell.replace('<!--BODY-->', lists(pages))
        with open(html_path, 'w', encoding='utf-8') as f:
            f.write(html)
        render(html_path, pdf_path)
        if attempt and page_map(pdf_path) == pages:
            break
    with fitz.open(pdf_path) as d:
        n = d.page_count
    print(f'{out_name}: {n} pages, {len(doc.figs)} figures, {len(doc.tabs)} tables, {len(doc.cited)} references')


if __name__ == '__main__':
    sys.path.insert(0, HERE)
    subprocess.run([sys.executable, os.path.join(HERE, 'charts.py')], check=True)
    subprocess.run([sys.executable, os.path.join(HERE, 'diagrams.py')], check=True)
    for k in (sys.argv[1:] or ['thesis', 'paper']):
        build(k)
