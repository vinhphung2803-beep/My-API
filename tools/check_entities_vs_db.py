"""Mô phỏng phần chính của Hibernate ddl-auto=validate: mỗi trường entity phải có cột tương ứng với kiểu tương thích trong PostgreSQL.
Chạy:  DATABASE_URL=postgresql://user:pass@host/db python tools/check_entities_vs_db.py   (cần: pip install psycopg2-binary)"""
import re, glob, os, psycopg2
J = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'java', 'attendqr_api', 'entity') + os.sep
cur = psycopg2.connect(os.environ.get('DATABASE_URL', 'postgresql://attend:attend@localhost/attendqr')).cursor()
COMPAT = {'Integer': {'integer'}, 'Long': {'bigint'}, 'BigDecimal': {'numeric'}, 'String': {'character varying', 'text'}, 'Boolean': {'boolean'}, 'LocalDate': {'date'},
          'OffsetDateTime': {'timestamp with time zone'}, 'LocalTime': {'time without time zone'}, 'Double': {'double precision'}, 'LocalDateTime': {'timestamp without time zone'}}
tot = bad = 0
for f in sorted(glob.glob(J + '*.java')):
    src = open(f, encoding='utf-8').read(); cls = os.path.basename(f)[:-5]
    t = re.search(r'@Table\(name\s*=\s*"(\w+)"', src)
    if not t: continue
    cur.execute("select column_name,data_type from information_schema.columns where table_name=%s", (t.group(1),))
    cols = dict(cur.fetchall())
    if not cols: print(f"SAI {cls}: bảng '{t.group(1)}' không tồn tại (đã chạy db/003_hr_system.sql chưa?)"); bad += 1; continue
    for m in re.finditer(r'((?:@\w+(?:\([^)]*\))?\s*)+)private\s+(\w+)\s+(\w+)\s*(?:=[^;]*)?;', src):
        ann, typ, name = m.groups()
        c = re.search(r'@Column\([^)]*name\s*=\s*"(\w+)"', ann)
        col = 'id' if '@Id' in ann else (c.group(1) if c else re.sub(r'([A-Z])', lambda x: '_' + x.group(1).lower(), name))
        tot += 1
        if col not in cols: bad += 1; print(f"SAI {cls}.{name}: cột '{col}' không có trong bảng {t.group(1)}")
        elif typ in COMPAT and cols[col] not in COMPAT[typ]: bad += 1; print(f"SAI {cls}.{name}: Java {typ} ↔ DB {cols[col]}")
print(f"Đã đối chiếu {tot} trường entity, {bad} sai")
raise SystemExit(1 if bad else 0)
