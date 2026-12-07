# Gearscope resistances (`resistances.json`)

The resistance display (client config `[resistances] display`) shows the total damage reduction per
damage type. Which damage types are shown and which attributes count as sources is read from
`assets/gearscope/gearscope/resistances.json`. The mod ships this file; resource packs (or KubeJS
client assets) can override it like any other asset.

## How the values are computed

For every row Gearscope builds a test damage source of the row's damage type on the client (from the
client's damage type registry, without an attacker) and asks every known source whether it reduces
that damage. The reductions multiply, exactly like the server applies them:

```
total reduction = 1 - (factor_1 × factor_2 × ...)      factor = 1 - reduction of one source
```

Example: 10 % + 8 % + 5 % = 1 - 0.90 × 0.92 × 0.95 = 21.3 % (not 23 %).

Sources:

- **Apotheosis** (if installed): `damage_reduction` affixes and gem bonuses on the items Apotheosis
  itself looks at: main hand, off hand and the four armor slots. Gearscope asks the affix / gem bonus
  directly, so custom affixes of type `apotheosis:damage_reduction` (any namespace) are found
  automatically. Apotheosis ignores them for damage that bypasses invulnerability or enchantments
  (void, `/kill`).
- **Accessory slots** (Accessories installed): see `accessory_slots` below.
- **Attribute sources** listed in `attribute_sources`.

Damage type tags are checked at runtime, so tags added by datapacks (or KubeJS) are respected.
The result is cached and recomputed when equipment, accessories, source attributes, damage type
tags or this file change.

## Format

```json
{
  "accessory_slots": "info",
  "rows": [
    { "id": "physical", "damage_type": "minecraft:player_attack", "order": 10 },
    { "id": "magic", "damage_type": "minecraft:magic", "order": 70 },
    { "id": "spells", "group": true, "order": 75 },
    { "id": "arcane", "parent": "spells", "damage_type": "spell_power:arcane", "order": 76 }
  ],
  "attribute_sources": [
    { "attribute": "spell_power:resistance.generic", "type": "spell_power_resistance" },
    { "attribute": "minecraft:generic.fall_damage_multiplier", "type": "multiplier", "damage_tag": "minecraft:is_fall" },
    { "attribute": "spell_engine:damage_taken", "type": "spell_engine_damage_taken" }
  ]
}
```

Only the topmost pack's file is used. A missing top-level entry keeps the built-in default (the
file shipped with Gearscope), so a pack that only changes `accessory_slots` does not need to copy
the rows. Invalid rows and sources are skipped with a warning in the log; reloading resources
(F3+T) re-reads the file.

### `accessory_slots`

How damage reductions on items in accessory slots are treated. Apotheosis (8.9.0) only applies
its affixes and gems to the hand and armor slots, not to accessory slots.

| Value | Meaning |
|---|---|
| `info` (default) | Listed in the tooltip in dark grey with "accessory slot, not counted", not counted. |
| `count` | Counted like armor (for packs that make them work in accessory slots). |
| `ignore` | Accessory slots are not looked at. |

### `rows`

| Key | Type | Required | Meaning |
|---|---|---|---|
| `id` | string | yes | Row id; unique. |
| `damage_type` | id | yes (not for groups) | Damage type used as the test damage source. Rows whose damage type does not exist (mod not installed) are skipped silently. |
| `group` | boolean | no | `true` makes the row a group: no damage type of its own, its value comes from the rows that name it as `parent`. |
| `order` | int | no | Sort order (default: position in the list × 10). |
| `parent` | string | no | Id of a group or of another row. Below a group: a member of the group (see below). Below a normal row: a sub row, shown indented below it and only if its value differs from the parent's (or `showAllSchools = true`); a visible sub row always brings its parent row along, even at 0 %. |
| `name` | string | no | Translation key of the name (default `gearscope.resist.<id>`). |
| `description` | string | no | Translation key of the description in the tooltip (default `gearscope.resist.<id>.desc`). |
| `icon` | object | no | Icon in front of the name, see [Icons](#icons). |
| `children_from_tag` | tag id | no | Groups only: every damage type in this tag becomes a member automatically, see below. |
| `exclude` | id[] | no | Groups only: damage types that `children_from_tag` never adds. |

Rows without any source are hidden unless `showZero = true`.

#### Icons

`"icon": { "attribute": "<attribute id>", "texture": "<ns>:textures/...png", "item": "<item id>" }`, every key
optional. They are tried in this order, the first one that exists is used:

1. `attribute`: the attribute's icon exactly like in the attribute list: the texture
   `<ns>:textures/attribute_icon/<path>.png` from an attribute icon resource pack, otherwise the icon glyph such a
   pack puts in front of the attribute's name.
2. `texture`: any texture, drawn at the attribute icon size.
3. `item`: an item (a potion without contents is drawn as a harming potion).

If none exists (mod or resource pack not installed), the row has no icon; nothing is logged. A member of a group
without an own icon uses the group's icon. Icons are drawn like attribute icons (same size, sub rows indented).

#### Automatic members (`children_from_tag`)

A group with `children_from_tag` gets a member for every damage type in that tag that is not already a row of
resistances.json and not listed in `exclude`. They follow the listed members, sorted by name, and are updated when the
tags change (`/reload`, joining a server). An automatic member gets:

- id: the damage type's path (`spell_power:water` -> `water`); if a row with that id exists or the path is one of
  Gearscope's own top-level rows (e.g. `fire`, `lightning`): `spell_<path>` for Spell Power damage types (the ids of
  the built-in `spell_fire` / `spell_lightning`), otherwise `<namespace>_<path>`;
- name: `gearscope.resist.<id>`; otherwise Spell Power's attribute name of that school without the generic "Spell
  Power" part ("Water Spell Power" -> "Water", "Wasser-Zauberkraft" -> "Wasser"); otherwise the path, capitalized;
- description: `gearscope.resist.<id>.desc`, otherwise `gearscope.resist.school.desc` ("Reduces damage from %s spells.");
- icon: attribute `<damage type id>`, texture `<ns>:textures/mob_effect/<path>.png`, otherwise the group's icon.

The default `spells` group uses `"children_from_tag": "spell_power:all"` with `"exclude": ["spell_power:healing",
"spell_power:generic"]`, so schools of add-ons such as More RPG Library (water, earth, air, nature) show up
automatically. Gearscope ships names and descriptions for water, earth, air and nature.

#### Groups

A group combines related damage types that usually have the same value, such as the spell schools:

- **All members have the same value** (rounded to 0.1 %) and `showAllSchools = false`: one row with the group's
  name and that value. Its tooltip lists the damage types it covers (icon and name) and the sources.
- **Values differ**, or `showAllSchools = true`: the group's name as a heading without value, the members indented
  below it with their own values. `showZero` applies to every member; the heading is shown while at least one member
  is shown. The heading's tooltip shows the description and the covered damage types.
- A group without existing members (mod not installed) or with nothing to show (all 0 %, `showZero = false`) is hidden.
- The tooltip title of a member names its group ("Spells › Lightning"), so it cannot be confused with a top-level
  row of the same name. Sub rows of a normal row name their parent row the same way.

Example, a pack's own group:

```json
{
  "rows": [
    { "id": "elements", "group": true, "order": 30 },
    { "id": "fire", "parent": "elements", "damage_type": "minecraft:on_fire" },
    { "id": "lightning", "parent": "elements", "damage_type": "minecraft:lightning_bolt" }
  ]
}
```

(plus `gearscope.resist.elements` and `gearscope.resist.elements.desc` in the pack's lang files).

Default rows:

| Id | Damage type | Icon (attribute, otherwise texture / item) | Notes |
|---|---|---|---|
| `physical` | `minecraft:player_attack` | `minecraft:generic.armor` / iron sword | Counts as physical for Apotheosis (`neoforge:is_physical`). |
| `projectile` | `minecraft:arrow` | `apothic_attributes:projectile_damage` / arrow | Physical and projectile. |
| `fire` | `minecraft:on_fire` | `apothic_attributes:fire_damage` / blaze powder | Burning; spell fire is not `minecraft:is_fire`. |
| `explosion` | `minecraft:explosion` | TNT | |
| `lightning` | `minecraft:lightning_bolt` | `spell_power:lightning` / lightning rod | |
| `fall` | `minecraft:fall` | `minecraft:generic.fall_damage_multiplier` / feather | Fall also counts as physical for Apotheosis. |
| `magic` | `minecraft:magic` | harming potion | `neoforge:is_magic` (Apotheosis "Magic"). Not in `c:is_magic`, so Spell Power's resistance does not apply to it. |
| `spells` | group | `spell_power:resistance.generic` / `spell_power:textures/mob_effect/generic.png` | The spell schools (Spell Power installed): combined into one "Spells" row, listed separately when their values differ. Members from `spell_power:all`. |
| `arcane`, `spell_fire`, `frost`, `soul`, `spell_lightning` | `spell_power:*` | `spell_power:<school>` / `spell_power:textures/mob_effect/<school>.png` | Members of `spells`. |

### `attribute_sources`

| Key | Type | Required | Meaning |
|---|---|---|---|
| `attribute` | id | yes | The attribute. Sources whose attribute does not exist (mod not installed) are skipped silently. |
| `type` | string | yes | See below. Unknown types are skipped with a warning. |
| `damage_tag` | id | no | `multiplier` only: the factor only applies to damage types with this tag (default: all damage). |

| Type | Factor |
|---|---|
| `spell_power_resistance` | Spell Power's own calculation (`SpellResistance.resist`), covering every Spell Power resistance attribute (also ones other mods register). It uses the client's `config/spell_power/attributes.json`; if the server uses a different config, the shown value can differ. |
| `multiplier` | The attribute value itself (e.g. fall damage multiplier 0.5 = 50 % reduction; values above 1 are shown as a negative reduction in red). |
| `spell_engine_damage_taken` | Attribute value / its default value (Spell Engine's "Damage Taken", base 100), for all damage. |

Attribute values are read from the player on the client. Attributes the server does not sync to
the client (e.g. `spell_engine:damage_taken` in Spell Engine 1.10.9) always show their base value.

With client config `[resistances] attributesInResists`:

- `MOVE` hides the source attributes in the attribute list (with `spell_power_resistance`, all Spell
  Power resistance attributes);
- `COPY` (default) shows them in both places;
- `OFF` shows them only in the attribute list. The resistance tooltip then sums them up in one
  "Attributes" line; they still count in the totals.

## Tooltip

Hovering a row shows, from top to bottom:

- the row's icon, its name and the total on the right (green: less damage, red: more damage);
- the description (`gearscope.resist.<id>.desc`) and, for groups, the damage types they cover. The title already says
  what the row is about, so short descriptions work best;
- one line per source: the item with its slot and the affix or gem name, or the attribute with its value, and the
  reduction on the right. Names that do not fit end with "…";
- with two or more counted sources, what is left of 100 damage after each of them ("100 damage → 80 → 72 → 66.2");
- with item sources, a note that void damage and `/kill` ignore them.

## Translation keys

| Key | Used for |
|---|---|
| `gearscope.resist.<id>` | Row name. |
| `gearscope.resist.<id>.desc` | Description in the row tooltip. |
| `gearscope.resist.title` | "Resists" tab. |
| `gearscope.group.resistances` | "Resistances" group (display `SCROLL_GROUP`). |
| `gearscope.resist.none` | Empty "Resists" tab. |
| `gearscope.resist.slot.<mainhand\|offhand\|head\|chest\|legs\|feet>` | Slot names in the tooltip. |
| `gearscope.resist.tooltip.*` | Tooltip texts. |

### Pack-specific texts

The built-in descriptions are neutral and only describe what the damage type itself covers, because which damage
counts as what depends on the pack. Packs can override any of these keys with a resource pack (or KubeJS client
assets, `assets/<namespace>/lang/<language>.json`) to explain their own setup. Example: a pack that adds all Spell
Power damage types to `neoforge:is_magic` (so Apotheosis "Magic" affixes also reduce spell damage) could set

```json
{
  "gearscope.resist.magic.desc": "Reduces magic damage, including all spells. Armor does not help against magic.",
  "gearscope.resist.spells.desc": "Reduces damage from spells. Includes all Magic reductions."
}
```

Gearscope checks the damage type tags at runtime, so the numbers follow such tag changes automatically; only the
texts need to be adjusted.
