// Pisan Mobil — eşya yığını (ItemStack) ve veri bileşenleri okuyucu (26.3 ağ biçimi).
// İstemciye giden bileşenler uzunluk önekli değil; bu yüzden her bileşenin biçimi birebir bilinmeli.
"use strict";
(function () {

let REG = null; // reg.json
const ident = r => r.str();
const optional = (r, f) => r.bool() ? f() : null;
const holderSet = r => { const n = r.vi(); if (n === 0) return { tag: r.str() }; const a = []; for (let i = 0; i < n - 1; i++) a.push(r.vi()); return a; };
// Holder<T>: 0 → satır içi değer, aksi halde kayıt kimliği + 1
const holder = (r, inline) => { const id = r.vi(); if (id > 0) return id - 1; if (!inline) throw new Error("satır içi holder"); return { inline: inline(r) }; };
const soundEvent = r => holder(r, r => ({ id: r.str(), range: optional(r, () => r.f32()) }));
const text = r => r.nbt();
const gameProfile = r => ({ id: r.uuid(), name: r.str(), props: propList(r) });
const propList = r => r.list(() => ({ name: r.str(), value: r.str(), sig: optional(r, () => r.str()) }));
function effectDetails(r) { const d = { amp: r.vi(), dur: r.vi(), ambient: r.bool(), particles: r.bool(), icon: r.bool() }; d.hidden = optional(r, () => effectDetails(r)); return d; }
const mobEffect = r => ({ effect: r.vi(), ...effectDetails(r) });
function consumeEffect(r) {
  const t = r.vi(); // apply_effects, remove_effects, clear_all_effects, teleport_randomly, play_sound
  const name = REG.consumeEffects ? REG.consumeEffects[t] : t;
  switch (name) {
    case "apply_effects": case 0: return { effects: r.list(() => mobEffect(r)), p: r.f32() };
    case "remove_effects": case 1: return { remove: holderSet(r) };
    case "clear_all_effects": case 2: return {};
    case "teleport_randomly": case 3: return { d: r.f32() };
    case "play_sound": case 4: return { sound: soundEvent(r) };
  }
  throw new Error("tüketim etkisi " + t);
}
const filterable = (r, f) => ({ raw: f(), filtered: optional(r, f) });
const template = r => ({ id: r.vi(), count: r.vi(), comp: readPatch(r) });
const colorList = r => r.list(() => r.i32());
const fwExplosion = r => ({ shape: r.vi(), colors: colorList(r), fade: colorList(r), trail: r.bool(), twinkle: r.bool() });
const blockPredicate = r => ({
  blocks: optional(r, () => holderSet(r)),
  props: optional(r, () => r.list(() => ({ name: r.str(), exact: r.bool() ? r.str() : [r.str(), r.str()] }))),
  nbt: optional(r, () => r.nbt()),
  comps: dataComponentMatchers(r),
});
function dataComponentMatchers(r) { // tam eşleşme listesi + kısmi önermeler
  const exact = r.list(() => { const t = r.vi(); return [t, readComponent(r, t)]; });
  const partial = r.vi(); if (partial) throw new Error("kısmi bileşen önermesi");
  return { exact };
}
const trimMaterial = r => holder(r, r => { throw new Error("satır içi süs malzemesi"); });

const C = {
  custom_data: r => r.nbt(), // eklentilerin PDC verisi (ag NBT)
  intangible_projectile: () => true,
  // varlik turu/renk bilesenleri (cogu kayit kimligi ya da enum: varint)
  "villager/variant": r => r.vi(), "wolf/variant": r => r.vi(), "wolf/sound_variant": r => r.vi(), "wolf/collar": r => r.vi(), "fox/variant": r => r.vi(), "salmon/size": r => r.vi(), "parrot/variant": r => r.vi(), "tropical_fish/pattern": r => r.vi(), "tropical_fish/base_color": r => r.vi(), "tropical_fish/pattern_color": r => r.vi(), "mooshroom/variant": r => r.vi(), "rabbit/variant": r => r.vi(), "pig/variant": r => r.vi(), "pig/sound_variant": r => r.vi(), "cow/variant": r => r.vi(), "cow/sound_variant": r => r.vi(), "chicken/sound_variant": r => r.vi(), "zombie_nautilus/variant": r => r.vi(), "frog/variant": r => r.vi(), "horse/variant": r => r.vi(), "llama/variant": r => r.vi(), "axolotl/variant": r => r.vi(), "cat/variant": r => r.vi(), "cat/sound_variant": r => r.vi(), "cat/collar": r => r.vi(), "sheep/color": r => r.vi(), "shulker/color": r => r.vi(), "cushion/color": r => r.vi(),
  max_stack_size: r => r.vi(), max_damage: r => r.vi(), damage: r => r.vi(), repair_cost: r => r.vi(), additional_trade_cost: r => r.vi(),
  unbreakable: () => true, creative_slot_lock: () => true, glider: () => true, waxed: () => true,
  use_effects: r => ({ sprint: r.bool(), interact: r.bool(), speed: r.f32() }),
  custom_name: text, item_name: text, minimum_attack_charge: r => r.f32(),
  damage_type: r => holder(r, r => r.str()),
  item_model: ident, tooltip_style: ident, note_block_sound: ident,
  lore: r => r.list(() => text(r)),
  rarity: r => r.vi(),
  enchantments: r => r.list(() => [r.vi(), r.vi()]), stored_enchantments: r => r.list(() => [r.vi(), r.vi()]),
  can_place_on: r => r.list(() => blockPredicate(r)), can_break: r => r.list(() => blockPredicate(r)),
  attribute_modifiers: r => r.list(() => {
    const e = { attr: r.vi(), id: r.str(), amount: r.f64(), op: r.vi(), slot: r.vi() };
    const dt = r.vi(); if (dt === 2) e.display = text(r); else e.display = dt; return e;
  }),
  custom_model_data: r => ({ floats: r.list(() => r.f32()), flags: r.list(() => r.bool()), strings: r.list(() => r.str()), colors: r.list(() => r.i32()) }),
  tooltip_display: r => ({ hide: r.bool(), hidden: r.list(() => r.vi()) }),
  enchantment_glint_override: r => r.bool(),
  food: r => ({ nutrition: r.vi(), sat: r.f32(), always: r.bool() }),
  consumable: r => ({ secs: r.f32(), anim: r.vi(), sound: soundEvent(r), particles: r.bool(), effects: r.list(() => consumeEffect(r)) }),
  use_remainder: r => template(r),
  use_cooldown: r => ({ secs: r.f32(), group: optional(r, () => r.str()) }),
  damage_resistant: r => holderSet(r),
  tool: r => ({ rules: r.list(() => ({ blocks: holderSet(r), speed: optional(r, () => r.f32()), drops: optional(r, () => r.bool()) })), speed: r.f32(), dmg: r.vi(), creative: r.bool() }),
  weapon: r => ({ dmg: r.vi(), disable: r.f32() }),
  attack_range: r => [r.f32(), r.f32(), r.f32(), r.f32(), r.f32(), r.f32()],
  enchantable: r => r.vi(),
  equippable: r => ({ slot: r.vi(), sound: soundEvent(r), asset: optional(r, () => r.str()), overlay: optional(r, () => r.str()), allowed: optional(r, () => holderSet(r)), b: [r.bool(), r.bool(), r.bool(), r.bool(), r.bool()], shear: soundEvent(r) }),
  repairable: r => holderSet(r),
  death_protection: r => r.list(() => consumeEffect(r)),
  blocks_attacks: r => ({ delay: r.f32(), scale: r.f32(), red: r.list(() => ({ type: optional(r, () => holderSet(r)), base: r.f32(), factor: r.f32(), horiz: r.f32() })), dmg: [r.f32(), r.f32(), r.f32()], bypass: optional(r, () => holderSet(r)), block: optional(r, () => soundEvent(r)), disable: optional(r, () => soundEvent(r)) }),
  piercing_weapon: r => ({ a: r.bool(), b: r.bool(), s1: optional(r, () => soundEvent(r)), s2: optional(r, () => soundEvent(r)) }),
  kinetic_weapon: r => { const cond = () => optional(r, () => ({ d: r.vi(), a: r.f32(), b: r.f32() })); return { a: r.vi(), b: r.vi(), c: [cond(), cond(), cond()], f: [r.f32(), r.f32()], s1: optional(r, () => soundEvent(r)), s2: optional(r, () => soundEvent(r)) }; },
  attack_animation: r => ({ type: r.vi(), dur: r.vi() }), interact_animation: r => ({ type: r.vi(), dur: r.vi() }),
  block_transformer: () => { throw new Error("block_transformer"); },
  villager_food: () => { throw new Error("villager_food"); },
  dye: r => r.vi(), base_color: r => r.vi(),
  dyed_color: r => r.i32(),
  map_id: r => r.vi(), map_post_processing: r => r.vi(),
  charged_projectiles: r => r.list(() => template(r)), bundle_contents: r => r.list(() => template(r)),
  potion_contents: r => ({ potion: optional(r, () => r.vi()), color: optional(r, () => r.i32()), effects: r.list(() => mobEffect(r)), name: optional(r, () => r.str()) }),
  potion_duration_scale: r => r.f32(),
  suspicious_stew_effects: r => r.list(() => [r.vi(), r.vi()]),
  writable_book_content: r => r.list(() => filterable(r, () => r.str())),
  written_book_content: r => ({ title: filterable(r, () => r.str()), author: r.str(), gen: r.vi(), pages: r.list(() => filterable(r, () => text(r))), resolved: r.bool() }),
  trim: r => ({ material: trimMaterial(r), pattern: holder(r) }),
  entity_data: r => ({ type: r.vi(), nbt: r.nbt() }), block_entity_data: r => ({ type: r.vi(), nbt: r.nbt() }),
  bucket_entity_data: r => r.nbt(),
  instrument: r => { const t = r.u8(); if (t === 0) return holder(r); return r.str(); }, // Either<Holder, ResourceKey> (EitherHolder)
  provides_trim_material: r => { const t = r.u8(); if (t === 0) return trimMaterial(r); return r.str(); },
  ominous_bottle_amplifier: r => r.vi(),
  jukebox_playable: r => { const t = r.u8(); if (t === 0) return holder(r); return r.str(); },
  provides_banner_patterns: r => holderSet(r),
  lodestone_tracker: r => ({ pos: optional(r, () => ({ dim: r.str(), pos: r.pos() })), tracked: r.bool() }),
  firework_explosion: fwExplosion,
  fireworks: r => ({ flight: r.vi(), explosions: r.list(() => fwExplosion(r)) }),
  profile: r => {
    const full = r.bool();
    const p = full ? gameProfile(r) : { name: optional(r, () => r.str()), id: optional(r, () => r.uuid()), props: propList(r) };
    p.patch = { body: optional(r, () => r.str()), cape: optional(r, () => r.str()), elytra: optional(r, () => r.str()), model: optional(r, () => r.vi()) };
    return p;
  },
  banner_patterns: r => r.list(() => ({ pattern: holder(r, r => ({ asset: r.str(), key: r.str() })), color: r.vi() })),
  pot_decorations: r => r.list(() => r.vi()),
  container: r => r.list(() => optional(r, () => template(r))),
  block_state: r => { const n = r.vi(), m = {}; for (let i = 0; i < n; i++) m[r.str()] = r.str(); return m; },
  bees: r => r.list(() => ({ data: r.nbt(), ticks: r.vi(), min: r.vi() })),
  sulfur_cube_content: () => { throw new Error("sulfur_cube_content"); },
  break_sound: soundEvent,
  compostable: () => { throw new Error("compostable"); }, cooking_fuel: () => { throw new Error("cooking_fuel"); }, brewing_fuel: () => { throw new Error("brewing_fuel"); },
  mob_visibility: () => { throw new Error("mob_visibility"); }, provides_pottery_pattern: () => { throw new Error("provides_pottery_pattern"); },
  sign_text_front: () => { throw new Error("sign_text"); }, sign_text_back: () => { throw new Error("sign_text"); },
};

function readComponent(r, type) {
  const name = REG.components[type], f = C[name];
  if (!f) throw new Error("bilinmeyen bileşen " + name);
  return f(r);
}
function readPatch(r) {
  const add = r.vi(), rem = r.vi(), comp = {};
  for (let i = 0; i < add; i++) { const t = r.vi(); comp[REG.components[t]] = readComponent(r, t); }
  for (let i = 0; i < rem; i++) { comp[REG.components[r.vi()]] = undefined; }
  return comp;
}
// ItemStack.OPTIONAL_STREAM_CODEC
function readItem(r) {
  const count = r.vi(); if (count <= 0) return null;
  const id = r.vi();
  return { id, name: REG.items[id], count, comp: readPatch(r) };
}
// Envanter tıklaması için HashedStack: bileşen özetleri (CRC32C). Sunucu uyuşmazlıkta tam eşyayı yeniden yollar,
// bu yüzden bileşenleri boş göndermek güvenli: sunucu farkı düzeltir.
function writeHashed(w, it) {
  if (!it) { w.bool(false); return; }
  w.bool(true); w.vi(it.id); w.vi(it.count); w.vi(0); w.vi(0);
}
function displayName(it) {
  if (!it) return "";
  const c = it.comp || {}, Core = (typeof module !== "undefined" ? require("./core.js") : window.Core);
  if (c.custom_name) return Core.plain(c.custom_name);
  if (c.item_name) return Core.plain(c.item_name);
  return Core.plain({ translate: "item.minecraft." + it.name, fallback: it.name.replace(/_/g, " ") });
}

const Items = { init(reg) { REG = reg; }, readItem, readPatch, writeHashed, displayName, C };
if (typeof module !== "undefined") module.exports = Items; else window.Items = Items;
})();
