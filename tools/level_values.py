"""Level addon blockconfig ureticisi.
Kullanim: python3 tools/level_values.py <EconomyShopGUI klasoru> <orijinal blockconfig.yml> <cikis yml> <cikis tablo tsv> [blok listesi txt]
Puan = market satis fiyati / 20 (cimen 0.1). Markette olmayan bloklar tarif/aile kurallariyla
(basamak, yarim blok, soyulmus kutuk, bakir oksit, saksi...) ya da elle verilen degerlerle puanlanir.
Level'e degerler PUAN x 100 tamsayi olarak yazilir (config.yml levelcost: 100)."""
import yaml,glob,sys,re
shopdir, src, out_yml, out_tbl = sys.argv[1:5]
extra = open(sys.argv[5]).read().split() if len(sys.argv)>5 else []
SELL={}; BUY={}; SPAWN={}
for f in glob.glob(shopdir+'/shops/**/*.yml',recursive=True):
    d=yaml.safe_load(open(f)) or {}
    for pg in (d.get('pages') or {}).values():
        for k,v in (pg.get('items') or {}).items():
            m=str(v.get('material','')).lower()
            if not m or v.get('enchantments') or v.get('potiontypes'): continue
            s=v.get('sell',-1) or -1; b=v.get('buy',-1) or -1
            if m=='spawner' and k.endswith('_spawner'):
                val = s if s>0 else (b/4 if b>0 else -1)
                if val>0: SPAWN.setdefault(k.lower(), val)
                continue
            if s>0: SELL.setdefault(m,s)
            if b>0: BUY.setdefault(m,b)
bc=yaml.safe_load(open(src)); B=bc['blocks']
for k in extra: B.setdefault(k, 1)
RATIO=0.0368   # Level varsayilan degeri -> puan (son care)

def market(k):
    if k in SELL: return SELL[k]/20
    if k in BUY: return BUY[k]/80
    return None

# --- teknik / elde edilemeyen: 0 puan ---
ZERO={'air','cave_air','void_air','bedrock','water','lava','bubble_column','fire','soul_fire','moving_piston','piston_head',
      'nether_portal','end_portal','end_gateway','frosted_ice','barrier','structure_void','light','structure_block','jigsaw',
      'command_block','chain_command_block','repeating_command_block','test_block','test_instance_block','end_portal_frame'}
# --- elle verilen puanlar (markette olmayan / ozel bloklar) ---
MANUAL={'grass_block':0.1,'cobblestone':0.01,'stone':0.01,'dirt':0.04,'spawner':50,'trial_spawner':50,'vault':5,'ominous_vault':10,
        'dragon_egg':500,'dragon_head':100,'dragon_wall_head':100,'player_head':0.5,'player_wall_head':0.5,
        'heavy_core':60,'reinforced_deepslate':5,'budding_amethyst':10,'sculk_shrieker':2,'sculk_catalyst':5,
        'sniffer_egg':5,'turtle_egg':2,'frogspawn':1,'powder_snow':0.1,'petrified_oak_slab':0.03,
        'suspicious_sand':0.5,'suspicious_gravel':0.5,'trial_spawner':50,'creaking_heart':3,'infested_stone':0.01}
ORE={'coal':('coal_block',1),'iron':('raw_iron_block',1),'copper':('raw_copper_block',3.5),'gold':('raw_gold_block',1),
     'diamond':('diamond_block',1),'emerald':('emerald_block',1),'lapis':('lapis_block',6.5),'redstone':('redstone_block',4.5)}
WOODS=['oak','spruce','birch','jungle','acacia','dark_oak','mangrove','cherry','pale_oak','bamboo','crimson','warped']
SRC={}
memo={}
def V(k, depth=0):
    if k in memo: return memo[k]
    if depth>8: return None
    v,s=rule(k,depth)
    if v is not None: memo[k]=v; SRC[k]=s
    return v

def first(cands,depth,mult=1.0,add=0.0):
    for c in cands:
        x=V(c,depth+1)
        if x is not None and x>0: return x*mult+add
    return None

def rule(k,d):
    if k in ZERO: return 0,'teknik'
    if k in MANUAL: return MANUAL[k],'elle'
    kk=k.replace('deepslate_','')
    if kk=='nether_quartz_ore': return (market('quartz_block') or 0)/4,'cevher'
    if kk=='nether_gold_ore': return (market('gold_block') or 0)/81*4,'cevher'
    if kk.endswith('_ore') and kk[:-4] in ORE:
        it,n=ORE[kk[:-4]]; p=market(it)
        if p: return p/9*n,'cevher'
    if k.endswith('_spawner') and k in SPAWN: return SPAWN[k]/20,'market'
    if k.endswith('_spawner'): return 50,'elle'
    m=market(k)
    if m is not None: return m,'market'
    # --- tarif / aile kurallari ---
    R=[]
    def r(pat,repl,mult=1.0,add=0.0):
        if re.search(pat,k): R.append(([re.sub(pat,x,k) for x in (repl if isinstance(repl,list) else [repl])],mult,add))
    r(r'_wall_hanging_sign$','_hanging_sign'); r(r'_wall_sign$','_sign'); r(r'_wall_banner$','_banner')
    r(r'_wall_fan$','_fan'); r(r'_wall_head$','_head'); r(r'_wall_skull$','_skull'); r(r'_wall_torch$','_torch'); r(r'^wall_torch$','torch')
    r(r'^potted_(.*)$',r'\1',1,(market('flower_pot') or 0.1))
    r(r'^stripped_','')
    r(r'^waxed_','',1,(market('honeycomb') or 2)/1 if False else 0.1)
    r(r'^(exposed|weathered|oxidized)_','')
    r(r'^(chipped|damaged)_anvil$','anvil',0.6)
    r(r'^infested_','')
    r(r'^(water|lava|powder_snow)_cauldron$','cauldron')
    r(r'^attached_(melon|pumpkin)_stem$',[r'\1_seeds']); r(r'^(melon|pumpkin)_stem$',[r'\1_seeds'])
    r(r'^carrots$','carrot'); r(r'^potatoes$','potato'); r(r'^beetroots$','beetroot_seeds'); r(r'^cocoa$','cocoa_beans')
    r(r'^torchflower_crop$','torchflower_seeds'); r(r'^pitcher_crop$','pitcher_pod'); r(r'^sweet_berry_bush$','sweet_berries')
    r(r'^cave_vines(_plant)?$','glow_berries'); r(r'^kelp_plant$','kelp'); r(r'^tall_seagrass$','seagrass',2)
    r(r'^(twisting|weeping)_vines_plant$',r'\1_vines'); r(r'^bamboo_sapling$','bamboo'); r(r'^big_dripleaf_stem$','big_dripleaf')
    r(r'^(.*)_candle_cake$',['cake'],1,(market('candle') or 0.1)); r(r'^candle_cake$','cake',1,(market('candle') or 0.1))
    r(r'^(.*)_carpet$',[r'\1_wool',r'\1_block',r'\1'],2/3)
    r(r'^(.*)_slab$',[r'\1',r'\1s',r'\1_planks',r'\1_block'],0.5)
    r(r'^(.*)_stairs$',[r'\1',r'\1s',r'\1_planks',r'\1_block'],1.5)
    r(r'^(.*)_wall$',[r'\1',r'\1s',r'\1_block'])
    r(r'^(polished|chiseled|cut|smooth|cracked|mossy)_(.*)$',[r'\2',r'\2s',r'\2_block'],1.1)
    r(r'^(.*)_bricks$',[r'\1',r'\1_block'],1.1); r(r'^(.*)_tiles$',[r'\1',r'\1_bricks'],1.1)
    r(r'^(.*)_wood$',[r'\1_log']); r(r'^(.*)_hyphae$',[r'\1_stem'])
    r(r'^(.*)_shelf$',[r'\1_planks'],3)
    r(r'^(.*)_copper_(.*)$',[r'copper_\2',r'cut_copper']); r(r'^copper_(bars|chain|lantern|torch|grate|bulb|door|trapdoor)$',['copper_block'],0.3)
    r(r'^iron_chain$','chain'); r(r'^chain$','iron_chain')
    # yeni agac turleri -> mese karsiligi
    r(r'^(red|yellow|orange)_poplar_leaves$','oak_leaves'); r(r'^redstone_wire$','redstone'); r(r'^tripwire$','string')
    r(r'^(dirt_path|farmland)$','dirt'); r(r'^potted_(flowering_)?azalea_bush$',[r'\1azalea'],1,(market('flower_pot') or 0.1))
    r(r'^(sulfur|cinnabar|potent_sulfur)$','stone',3); r(r'^sulfur_spike$','pointed_dripstone')
    for w in ('pale_oak','cherry','mangrove','bamboo','poplar'):
        r('^'+w+'_','oak_')
    r(r'^pale_(moss_block|moss_carpet)$',r'\1'); r(r'^pale_hanging_moss$','moss_carpet')
    r(r'^(open|closed)_eyeblossom$','poppy',2)
    r(r'^bamboo_(block|mosaic|planks)$','oak_planks',0.9)
    r(r'_head$','skeleton_skull')
    for cands,mult,add in R:
        x=first([c for c in cands if c!=k],d,mult,add)
        if x is not None: return x,'tarif'
    if k in B and B[k]>0: return B[k]*RATIO,'level'
    return None,None

vals={}
for k in B:
    v=V(k)
    vals[k]=v if v is not None else 0
ints={}
for k,v in vals.items():
    n=int(round(v*100))
    if v>0 and n==0: n=1
    ints[k]=n
bc['blocks']=dict(sorted(ints.items()))
hdr=open(src).read().split('limits:')[0]
hdr+="# PISAN: degerler PUAN x 100 olarak yazilir (cimen 10 = 0.1 puan). config.yml'de levelcost: 100\n# Tum bloklar puanlidir: market satis fiyati / 20, markette olmayanlar tarif/aile kurallari veya elle (tools/level_values.py)\n"
open(out_yml,'w').write(hdr+yaml.safe_dump({k:bc[k] for k in bc}, sort_keys=False, allow_unicode=True))
with open(out_tbl,'w') as t:
    t.write("blok\tpuan\tkaynak\n")
    for k,n in sorted(ints.items(), key=lambda x:(-x[1],x[0])): t.write(f"{k}\t{n/100:g}\t{SRC.get(k,'-')}\n")
from collections import Counter
print(len(ints), Counter(SRC.get(k,'-') for k in ints))
print('LEVEL-FALLBACK:', sorted(k for k in ints if SRC.get(k)=='level'))
print('ZERO:', sorted(k for k,n in ints.items() if n==0 and SRC.get(k)!='teknik'))
