#!/usr/bin/env python3
"""1.21.11 icin Mojang adlari ile Fabric ara adlarini tek dosyada birlestirir (official, intermediary, named).
Kullanim: python3 -I esleme.py <client_mappings.txt> <intermediary-v2.jar> <cikti.tiny>"""
import re, sys, zipfile

txt, inter, out = sys.argv[1:]
PRIM = {'void': 'V', 'int': 'I', 'float': 'F', 'double': 'D', 'long': 'J', 'boolean': 'Z', 'byte': 'B', 'short': 'S', 'char': 'C'}
lines = [l.rstrip('\n') for l in open(txt, encoding='utf8') if not l.lstrip().startswith('#')]
obf = {}
for l in lines:
    if not l.startswith(' '):
        a, b = l[:-1].split(' -> ')
        obf[a.replace('.', '/')] = b.replace('.', '/')

def desc(t):
    n = t.count('[]'); t = t.replace('[]', '')
    return '[' * n + (PRIM.get(t) or 'L%s;' % obf.get(t.replace('.', '/'), t.replace('.', '/')))

named, cur = {}, None
for l in lines:
    if not l.startswith(' '):
        a, b = l[:-1].split(' -> '); cur = b.replace('.', '/'); named[cur] = (a.replace('.', '/'), {}); continue
    left, o = l.strip().split(' -> ')
    left = re.sub(r'^\d+:\d+:', '', left); left = re.sub(r':\d+:\d+$', '', left)
    t, rest = left.split(' ', 1)
    if '(' in rest:
        n, a = rest[:-1].split('(')
        named[cur][1][('m', o, '(' + ''.join(desc(x) for x in a.split(',') if x) + ')' + desc(t))] = n
    else:
        named[cur][1][('f', o, desc(t))] = rest

with zipfile.ZipFile(inter) as z:
    src = z.read('mappings/mappings.tiny').decode('utf8').split('\n')
res = ['tiny\t2\t0\tofficial\tintermediary\tnamed']; miss = 0
for l in src[1:]:
    p = l.split('\t')
    if p[0] == 'c':
        cur = p[1]; res.append(f'c\t{p[1]}\t{p[2]}\t{named.get(cur, (p[2],))[0]}')
    elif len(p) > 4 and p[1] in ('m', 'f'):
        n = named.get(cur, (0, {}))[1].get((p[1], p[3], p[2]))
        miss += n is None
        res.append(f'\t{p[1]}\t{p[2]}\t{p[3]}\t{p[4]}\t{n or p[4]}')
open(out, 'w', encoding='utf8').write('\n'.join(res) + '\n')
print('esleme satiri', len(res), 'adsiz', miss)
