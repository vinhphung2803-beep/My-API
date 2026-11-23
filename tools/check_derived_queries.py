"""Kiểm tra tên phương thức truy vấn dẫn xuất của Spring Data (findByXxxAndYyy...) khớp thuộc tính của entity.
Sai tên thuộc tính => ứng dụng KHÔNG khởi động được. Chạy:  python tools/check_derived_queries.py"""
import re, glob, os
J = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'java', 'attendqr_api') + os.sep
OPS = ['GreaterThanEqual','LessThanEqual','GreaterThan','LessThan','IsNull','IsNotNull','Between','NotIn','In','True','False','IgnoreCase','Not','Like','Containing','StartingWith','After','Before']
def fields(entity):
    return set(re.findall(r'private\s+[\w<>.]+\s+(\w+)\s*(?:=|;)', open(J + f'entity/{entity}.java', encoding='utf-8').read()))
bad = checked = 0
for f in sorted(glob.glob(J + 'repository/*Repository.java')):
    src = open(f, encoding='utf-8').read()
    ent = re.search(r'JpaRepository<(\w+),', src).group(1); fl = fields(ent)
    for q in re.finditer(r'^\s*(?:Optional<[^>]+>|List<[^>]+>|long|boolean|[\w<>]+)\s+((?:find|count|exists)\w*)\(', src, re.M):
        name = q.group(1)
        if '@Query' in src[:q.start()].rstrip().split('\n')[-1]: continue
        body = re.sub(r'^(find|count|exists)(All|Top\d+|First\d*|Distinct)*By', '', name)
        if body == name: continue
        order = ''
        if 'OrderBy' in body: body, order = body.split('OrderBy', 1)
        props = []
        for part in (re.split(r'And|Or(?=[A-Z])', body) if body else []):
            p, ch = part, True
            while ch:
                ch = False
                for op in OPS:
                    if p.endswith(op) and len(p) > len(op): p = p[:-len(op)]; ch = True
            props.append(p)
        props += [re.sub(r'(Asc|Desc)$', '', x) for x in re.split(r'(?<=Asc)|(?<=Desc)', order) if x]
        for p in props:
            if not p: continue
            prop = p[0].lower() + p[1:]; checked += 1
            if prop not in fl: bad += 1; print(f"SAI: {os.path.basename(f)}.{name}: '{prop}' không có trong {ent}")
print(f"Đã kiểm tra {checked} thuộc tính, {bad} sai")
raise SystemExit(1 if bad else 0)
