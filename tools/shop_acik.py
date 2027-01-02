#!/usr/bin/env python3
"""Dukkanda "al, uret, sat" para acigi arar: her esyanin en ucuz elde edilme bedelini (satin alma ya da tarif zinciri)
iki modun carpanlariyla hesaplar, satis fiyati bunu geciyorsa listeler. --duzelt verilirse satis fiyatini kisar.

  python3 -I tools/shop_acik.py <paper-26.3.jar> server-config/plugins/EconomyShopGUI/shops pisancore/src/main/resources/mod-fiyat.yml [--duzelt]
"""
import yaml,glob,json,zipfile,re,sys,collections
FIX='--duzelt' in sys.argv; sys.argv=[a for a in sys.argv if a!='--duzelt']
Z=zipfile.ZipFile(sys.argv[1]); R=[json.loads(Z.read(n)) for n in Z.namelist() if n.startswith('data/minecraft/recipe/') and n.endswith('.json')]
T={n[len('data/minecraft/tags/item/'):-5]:json.loads(Z.read(n))['values'] for n in Z.namelist() if n.startswith('data/minecraft/tags/item/') and n.endswith('.json')}
def res(i):
    if isinstance(i,list): return [x for j in i for x in res(j)]
    if isinstance(i,dict): i=i.get('item') or '#'+i['tag']
    if i[0]=='#': return [x for j in T.get(i[1:].replace('minecraft:',''),[]) for x in res(j if isinstance(j,str) else j['id'])]
    return [i.replace('minecraft:','').upper()]
rules=yaml.safe_load(open(sys.argv[3]))['kurallar'] if len(sys.argv)>3 else []
def rule(m):
    for r in rules:
        if re.fullmatch(r['esya'],m): return r
buy,sell={},{}; PL={'material','buy','sell','stack-size','displayname','slot','hidden','name','lore'}
for f in glob.glob(sys.argv[2]+'/**/*.yml',recursive=True):
    y=yaml.safe_load(open(f)) or {}
    for p in (y.get('pages') or {}).values():
        for i in (p.get('items') or {}).values():
            if not set(i)<=PL or 'material' not in i: continue
            m=i['material'].upper(); n=i.get('stack-size',1) or 1
            if (i.get('buy') or -1)>0: buy[m]=min(buy.get(m,9e9),i['buy']/n)
            if (i.get('sell') or -1)>0: sell[m]=max(sell.get(m,0),i['sell']/n)
rec=[]
for r in R:
    t=r['type'].split(':')[1]
    o=r.get('result'); 
    if not o: continue
    out,c=(o,1) if isinstance(o,str) else (o.get('id'),o.get('count',1))
    if not out: continue
    if t=='crafting_shaped': ing=[res(r['key'][ch]) for row in r['pattern'] for ch in row if ch!=' ']
    elif t=='crafting_shapeless': ing=[res(i) for i in r['ingredients']]
    elif t in('smelting','blasting','smoking','campfire_cooking','stonecutting'): ing=[res(r['ingredient'])]
    elif t=='smithing_transform': ing=[res(r[k]) for k in('template','base','addition') if k in r]
    elif t=='crafting_transmute': ing=[res(r['input']),res(r['material'])]
    else: continue
    rec.append((out.replace('minecraft:','').upper(),c,ing))
extra=[('WATER_BUCKET',1,[['BUCKET']])]
cap={}
for mode in ('skyblock','smp'):
    k=lambda m:(rule(m) or {}).get(mode,1)
    cost={m:b*k(m) for m,b in buy.items()}; how={}
    for _ in range(12):
        for o,c,ing in rec+extra:
            s=0
            for a in ing:
                v=min((cost.get(x,9e9) for x in a),default=9e9); s+=v
            if s/c<cost.get(o,9e9)-1e-9: cost[o]=s/c; how[o]=[min(a,key=lambda x:cost.get(x,9e9)) for a in ing]
    bad=sorted(((sell[m]*k(m)/cost[m],m) for m in sell if m in cost and sell[m]*k(m)>cost[m]),reverse=True)
    print(mode,'acik',len(bad)); 
    for r,m in bad[:25]: print('   %.2f %s al-uret %.2f sat %.2f'%(r,m,cost[m],sell[m]*k(m)),collections.Counter(how.get(m,[])))
    for r,m in bad: cap[m]=min(cap.get(m,9e9),.9*cost[m]/k(m))
if FIX:
    n=0
    for f in glob.glob(sys.argv[2]+'/**/*.yml',recursive=True):
        L=open(f,encoding='utf-8',newline='').read().split('\n'); st=None
        def flush(a,b):
            global n
            blk={}
            for q in range(a,b):
                g=re.match(r'\s+(material|sell|stack-size):\s*(\S+)\s*$',L[q])
                if g: blk[g[1]]=(q,g[2].strip("'\""))
            if 'material' not in blk or 'sell' not in blk: return
            m=blk['material'][1].upper(); c=int(blk.get('stack-size',(0,1))[1]); q,v=blk['sell']
            if m in cap and float(v)/c>cap[m]:
                new=max(.01,int(cap[m]*c*100)/100); L[q]=L[q].replace(v,str(new)); n+=1; print('  ',m,v,'->',new,'(',c,'adet )')
        for q,l in enumerate(L+['']):
            if re.match(r' {6}\S',l) or q==len(L):
                if st is not None: flush(st,q)
                st=q
        open(f,'w',encoding='utf-8',newline='').write('\n'.join(L))
    print(n,'fiyat kisildi')
