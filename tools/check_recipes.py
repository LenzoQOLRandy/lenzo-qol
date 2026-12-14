#!/usr/bin/env python3
"""Prüft die eingebauten Rezepte (details.json) gegen das aktuelle RandyMC-Wiki.

Aufruf:  python3 tools/check_recipes.py
Vergleicht für jedes Item mit Rezept die Liste „Du brauchst insgesamt“ mit
https://randymc.de/wiki/items/<id>.md (Abschnitt „## Rezept“) und prüft,
dass das Werkbank-Raster genau diese Mengen ergibt. Exit-Code 1 bei Abweichungen.
"""
import json, re, sys, urllib.request, urllib.error, concurrent.futures as cf

W = 'src/main/resources/assets/blazetracker/wiki/'
UA = {'User-Agent': 'lenzo-qol-recipe-check/1.0'}
details = json.load(open(W + 'details.json', encoding='utf-8'))

def wiki(i):
    try:
        t = urllib.request.urlopen(urllib.request.Request(
            'https://randymc.de/wiki/items/' + urllib.request.quote(i) + '.md', headers=UA), timeout=30).read().decode()
    except urllib.error.HTTPError as e:
        return i, ('fehlt' if e.code == 404 else 'fehler')
    except Exception:
        return i, 'fehler'
    m = re.search(r'## Rezept(.*?)(\n## |\Z)', t, re.S)
    if not m:
        return i, {}
    return i, {a.split('/items/')[-1].rstrip(')'): int(n)
               for n, a in re.findall(r'-\s*(\d+)×\s*\[[^\]]*\]\((\S+?)\)', m.group(1))}

ids = [k for k, v in details.items() if v['recipes']]
bad = 0
with cf.ThreadPoolExecutor(4) as ex:
    for i, w in ex.map(wiki, ids):
        r = details[i]['recipes'][0]
        mine = {n: q for n, q in r['needs']}
        grid = {}
        for c in r['cells']:
            if c and not c[4] and c[0] and c[0] != i:
                grid[c[0]] = grid.get(c[0], 0) + c[3]
        if grid != mine:
            print(f'RASTER  {i}: Raster {grid} != needs {mine}'); bad += 1
        if w in ('fehlt', 'fehler'):
            print(f'HINWEIS {i}: keine Wiki-Seite ({w}), nicht geprüft')
        elif w != mine:
            print(f'WIKI    {i}: Mod {mine} != Wiki {w}'); bad += 1
print(f'{len(ids)} Rezepte geprüft, {bad} Abweichungen')
sys.exit(1 if bad else 0)
