"""Static landing-page regression checks (Python stdlib, no network)."""
from html.parser import HTMLParser
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit
import sys

ROOT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / 'website'
ROOT = ROOT.resolve()
VOID = set('area base br col embed hr img input link meta param source track wbr'.split())

class Page(HTMLParser):
    def __init__(self, path):
        super().__init__(convert_charrefs=True)
        self.path, self.nodes, self.stack = path, [], []
        self.feed(path.read_text(encoding='utf-8'))

    def handle_starttag(self, tag, attrs):
        node = {'tag': tag, 'attrs': dict(attrs), 'parents': list(self.stack), 'text': ''}
        self.nodes.append(node)
        if tag not in VOID: self.stack.append(node)

    def handle_endtag(self, tag):
        for i in reversed(range(len(self.stack))):
            if self.stack[i]['tag'] == tag:
                del self.stack[i:]
                break

    def handle_data(self, text):
        for node in self.stack:
            node['text'] += text

    def select(self, tag=None, cls=None):
        return [n for n in self.nodes if (not tag or n['tag'] == tag)
                and (not cls or cls in n['attrs'].get('class', '').split())]

    def ids(self):
        return [n['attrs']['id'] for n in self.nodes if 'id' in n['attrs']]

def assert_page(lang, path):
    page = Page(path)
    assert page.select('html')[0]['attrs']['lang'] == lang
    assert len(page.select('h1')) == 1
    assert page.select(cls='universe-tagline')[0]['text'] == 'Three Worlds, One Universe.'
    assert 'YOUR FOOTBALL SAVE, YOUR CONTROL.' in [n['text'] for n in page.select(cls='eyebrow')]
    cards = page.select('article', 'feature')
    assert [c['attrs']['class'].split()[-1] for c in cards] == ['career', 'compete', 'manage', 'customize']
    headings = [n['text'] for n in page.select('h3') if any('feature' in p['attrs'].get('class', '').split() for p in n['parents'])]
    assert len(headings) == len(set(headings)) == 4
    prices = [n for n in page.select('strong') if any('price-grid' in p['attrs'].get('class', '').split() for p in n['parents'])]
    assert len(prices) == 18
    assert len(page.select(cls='catalog-status')) == 1
    assert len(page.select('img','hero-photo')) == 1
    assert not page.select('svg','hero-ball') and not page.select('script')
    ids = page.ids(); assert len(ids) == len(set(ids))
    assert 't.me/KeeyX' not in path.read_text()
    for n in page.nodes:
        url = n['attrs'].get('href') or n['attrs'].get('src')
        if not url: continue
        parsed = urlsplit(url)
        if parsed.scheme or parsed.netloc: continue
        target = (ROOT / parsed.path.lstrip('/') if parsed.path.startswith('/') else path.parent / unquote(parsed.path)) if parsed.path else path
        if target.is_dir(): target = target / 'index.html'
        assert target.is_file(), (lang, url)
        if parsed.fragment and target.suffix == '.html':
            assert parsed.fragment in Page(target).ids(), (lang,url)
    print(lang.upper()+': 4 unique features, both slogans, 18 price entries, catalog notice, local links and images PASS')

assert_page('id',ROOT/'index.html')
assert_page('en',ROOT/'en/index.html')
css=(ROOT/'style.css').read_text()
assert css.count('{')==css.count('}')
assert '@media(max-width:860px)' in css and '@media(max-width:460px)' in css
assert '@media(prefers-reduced-motion:reduce)' in css
assert not re.search(r'@keyframes|backdrop-filter|filter:blur', css)
for match in re.findall(r'url\(["\']?([^)"\']+)', css): assert (ROOT/match).is_file()
size=0
for image in (ROOT/'assets').glob('*.webp'):
    data=image.read_bytes()
    assert data[:4]==b'RIFF' and data[8:12]==b'WEBP'
    assert int.from_bytes(data[4:8],'little')+8==len(data)
    size += len(data)
assert 0<size<150000
assert (ROOT/'CNAME').read_text().strip()=='keeyx.web.id'
print(f'Static CSS, reduced-motion rule, WebP container integrity, {size} asset bytes, and CNAME PASS')
