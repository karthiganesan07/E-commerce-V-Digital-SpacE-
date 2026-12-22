"""V DigitaL SpacE Catalog Image QA & Validation Audit Script (Section 9 Compliance)."""

import argparse
import csv
import hashlib
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request
from collections import defaultdict
from PIL import Image, ImageStat

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
ENV_LOCAL = os.path.join(REPO_ROOT, 'springboot-microservices', '.env.local')
PUBLIC_DIR = os.path.join(REPO_ROOT, 'frontend', 'public')
PSQL_EXE = r'E:\PostgreSQL\pgsql\bin\psql.exe'


def load_pg_env():
    env = os.environ.copy()
    if os.path.exists(ENV_LOCAL):
        with open(ENV_LOCAL, 'r', encoding='utf-8') as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith('#') or '=' not in line:
                    continue
                k, v = line.split('=', 1)
                env.setdefault(k.strip(), v.strip().strip('"').strip("'"))
    if not env.get('PGPASSWORD') and env.get('DB_PASSWORD'):
        env['PGPASSWORD'] = env['DB_PASSWORD']
    return env


def fetch_products_from_db():
    env = load_pg_env()
    db_user = env.get('DB_USERNAME', 'admin')
    sql = (
        "COPY (SELECT p.id, p.sku, COALESCE(p.brand,''), p.name, "
        "COALESCE(c.name,''), COALESCE(sc.name,''), COALESCE(p.image_url,''), p.active "
        "FROM product p "
        "LEFT JOIN category c ON p.category_id = c.id "
        "LEFT JOIN category sc ON p.subcategory_id = sc.id "
        "ORDER BY p.id) TO STDOUT WITH (FORMAT CSV)"
    )
    res = subprocess.run(
        [PSQL_EXE, '-h', '127.0.0.1', '-p', '5432', '-U', db_user, '-d', 'product', '-P', 'pager=off', '-c', sql],
        env=env,
        capture_output=True,
        text=True,
        encoding='utf-8',
        check=True,
    )
    rows = []
    for rec in csv.reader(res.stdout.splitlines()):
        if len(rec) < 8:
            continue
        rows.append({
            'id': int(rec[0]),
            'sku': rec[1],
            'brand': rec[2],
            'name': rec[3],
            'category': rec[4],
            'subcategory': rec[5],
            'image_url': rec[6].strip(),
            'active': rec[7].lower() in ('t', 'true', '1'),
        })
    return rows


def check_http_url(url):
    try:
        req = urllib.request.Request(url, headers={'User-Agent': 'V DigitaL SpacEImageAudit/1.0'})
        with urllib.request.urlopen(req, timeout=5) as resp:
            ctype = resp.headers.get('Content-Type', '')
            body = resp.read(256)
            return resp.status, ctype, len(body)
    except urllib.error.HTTPError as e:
        return e.code, '', 0
    except Exception:
        return 0, '', 0


def audit_catalog(base_url='http://localhost:5174', check_http=True):
    rows = fetch_products_from_db()
    active_rows = [r for r in rows if r['active']]

    missing = []
    placeholders = []
    broken = []
    low_res = []
    blank_imgs = []
    url_map = defaultdict(list)
    hash_map = defaultdict(list)
    verified_unique = []

    for r in active_rows:
        url = r['image_url']
        if not url:
            missing.append(r)
            continue

        url_map[url].append(r)
        is_svg = url.lower().endswith('.svg')
        if is_svg:
            placeholders.append(r)

        if url.startswith('/'):
            disk_path = os.path.join(PUBLIC_DIR, url.lstrip('/').replace('/', os.sep))
            if not os.path.exists(disk_path) or os.path.getsize(disk_path) < 100:
                broken.append({**r, 'reason': 'Missing or empty file on disk'})
                continue

            if not is_svg:
                try:
                    with open(disk_path, 'rb') as f:
                        digest = hashlib.sha256(f.read()).hexdigest()
                    hash_map[digest].append(r)
                    with Image.open(disk_path) as im:
                        w, h = im.size
                        rgb = im.convert('RGB')
                        stddev = max(ImageStat.Stat(rgb).stddev)
                        if w < 300 or h < 200:
                            low_res.append({**r, 'size': f'{w}x{h}'})
                        elif stddev < 4.0:
                            blank_imgs.append({**r, 'stddev': round(stddev, 2)})
                        else:
                            verified_unique.append(r)
                except Exception as exc:
                    broken.append({**r, 'reason': f'Corrupt image: {exc}'})
                    continue

            if check_http:
                status, ctype, _ = check_http_url(base_url.rstrip('/') + url)
                if status != 200:
                    broken.append({**r, 'reason': f'HTTP {status} from {base_url}{url}'})
        else:
            if check_http:
                status, ctype, nbytes = check_http_url(url)
                if status != 200 or ('image/' not in ctype.lower() and not is_svg) or nbytes < 100:
                    broken.append({**r, 'reason': f'External URL failure HTTP {status} ({ctype})'})

    duplicate_urls = {u: [p['sku'] for p in items] for u, items in url_map.items() if len(items) > 1}
    duplicate_hashes = {h: [p['sku'] for p in items] for h, items in hash_map.items() if len(items) > 1}

    report = {
        'total_products_in_db': len(rows),
        'active_products': len(active_rows),
        'products_with_image_url': len(active_rows) - len(missing),
        'products_without_image_url': len(missing),
        'unique_verified_raster_products': len(verified_unique) - sum(len(v) - 1 for v in duplicate_hashes.values()),
        'svg_placeholder_products': len(placeholders),
        'broken_or_unreadable_urls': len(broken),
        'duplicate_url_groups': len(duplicate_urls),
        'duplicate_file_hash_groups': len(duplicate_hashes),
        'low_resolution_images': len(low_res),
        'blank_images': len(blank_imgs),
        'missing_skus': [r['sku'] for r in missing],
        'broken_details': broken[:25],
        'duplicate_url_sample': dict(list(duplicate_urls.items())[:15]),
        'duplicate_hash_groups_detail': duplicate_hashes,
        'placeholder_skus_remaining': [r['sku'] for r in placeholders],
    }
    return report


def main():
    parser = argparse.ArgumentParser(description='Audit V DigitaL SpacE product images (Section 9 QA)')
    parser.add_argument('--base-url', default='http://localhost:5174')
    parser.add_argument('--no-http', action='store_true')
    parser.add_argument('--strict', action='store_true', help='Fail unless 100%% active products have unique non-SVG verified raster images')
    parser.add_argument('--json-out', default='')
    args = parser.parse_args()

    report = audit_catalog(base_url=args.base_url, check_http=not args.no_http)
    if args.json_out:
        with open(args.json_out, 'w', encoding='utf-8') as f:
            json.dump(report, f, indent=2)

    print('=== V DigitaL SpacE Product Image QA Report ===')
    for k in (
        'total_products_in_db',
        'active_products',
        'products_with_image_url',
        'products_without_image_url',
        'unique_verified_raster_products',
        'svg_placeholder_products',
        'broken_or_unreadable_urls',
        'duplicate_url_groups',
        'duplicate_file_hash_groups',
        'low_resolution_images',
        'blank_images',
    ):
        print(f'{k:<36}: {report[k]}')

    if report['broken_or_unreadable_urls'] > 0:
        print('\nBroken URLs:')
        for b in report['broken_details']:
            print(' -', b['sku'], b['image_url'], '->', b['reason'])

    if args.strict:
        ok = (
            report['products_without_image_url'] == 0
            and report['broken_or_unreadable_urls'] == 0
            and report['svg_placeholder_products'] == 0
            and report['duplicate_url_groups'] == 0
            and report['duplicate_file_hash_groups'] == 0
        )
        sys.exit(0 if ok else 2)
    sys.exit(1 if report['broken_or_unreadable_urls'] > 0 else 0)


if __name__ == '__main__':
    main()
