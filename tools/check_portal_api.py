"""Kiểm tra mọi lời gọi API trong portal.html khớp một endpoint có thật trong controller (phát hiện sai đường dẫn/phương thức sau khi sửa code).
Chạy:  python tools/check_portal_api.py"""
import re, glob, os
ROOT = os.path.join(os.path.dirname(__file__), '..')
B = os.path.join(ROOT, 'src', 'main', 'java', 'attendqr_api', 'controller') + os.sep
html = open(os.path.join(ROOT, '..', '..', 'portal.html'), encoding='utf-8').read()
js = re.search(r'<script>(.*)</script>', html, re.S).group(1)
eps = []
for f in glob.glob(B + '*.java'):
    src = open(f, encoding='utf-8').read()
    base = re.search(r'@RequestMapping\("([^"]*)"\)', src); base = base.group(1) if base else ''
    for m in re.finditer(r'@(Get|Post|Put|Delete)Mapping(?:\(([^)]*)\))?', src):
        sub = re.search(r'"([^"]*)"', m.group(2) or ''); pat = (base + (sub.group(1) if sub else '')).rstrip('/') or '/'
        eps.append((m.group(1).upper(), '^' + re.sub(r'\\\{[^}]+\\\}', '[^/]+', re.escape(pat)) + '$'))
def norm(p):
    q = re.sub(r'\$\{[^}]*\}', '1', p.split('?')[0]); return (q + '1') if q.endswith('/') else q.rstrip('/')
calls = [(m.group(1), m.group(3)) for m in re.finditer(r'api\("(GET|POST|PUT|DELETE)",\s*([`"])((?:(?!\2).)*)\2', js)]
calls += [('GET', m.group(2)) for m in re.finditer(r'download\(\s*([`"])((?:(?!\1).)*)\1', js)]
miss = [(m, norm(p)) for m, p in calls if not any(x == m and re.match(rx, norm(p)) for x, rx in eps)]
print(f"{len(calls)} lời gọi API trong portal.html, {len(miss)} không khớp endpoint nào", miss or '')
raise SystemExit(1 if miss else 0)
