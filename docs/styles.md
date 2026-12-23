# Gearscope styles (`gearscope/styles/*.json`)

A style is a look of the Gearscope screen: the background, the slot textures and the colors of everything Gearscope draws
itself (tabs, arrows, buttons, the attribute list). Positions come from `layout.json` (see [layout.md](layout.md)); a style
can move them for itself with its own `layout` section (see [Own positions](#own-positions-layout)).

Gearscope ships four styles:

| Id | Name | Look |
|---|---|---|
| `gearscope:original` | Original | Wood, leather and parchment (default) |
| `gearscope:hudscope` | Hudscope | Dark stone and copper; everything in rows (inventory, hotbar, crafting grid, side strips, tab slots) in recessed fields, frames outside the slots, own positions |
| `gearscope:vanilla` | Vanilla | Grey like the vanilla containers |
| `gearscope:ashen` | Ashen | Ashen grey with grids, scroll on the right |

Players pick a style in the Gearscope settings screen (Mods → Gearscope → Config, or the style button on the Gearscope
screen). The choice is saved in `config/gearscope-client.toml`, `[style] style = "gearscope:original"`. Pack makers can
set that value in their default config.

## Where style files go

Every file `assets/<namespace>/gearscope/styles/<name>.json` in any resource pack (or KubeJS client assets) is a style with
the id `<namespace>:<name>`. All loaded styles show up in the selection, sorted by `order`, then by name. F3+T reloads
them.

- **Add a style:** put a file in your own namespace, e.g. `assets/mypack/gearscope/styles/dark.json` → `mypack:dark`.
- **Change a built-in style:** put a file with the same path, e.g. `assets/gearscope/gearscope/styles/vanilla.json`. The
  topmost resource pack wins; nothing is merged, so copy the original file and change what you need.
- **Change the original style's textures only:** replacing `assets/gearscope/textures/gui/background.png`, `slot.png` or
  `slot_cosmetic.png` still works as before 0.5.0; it only changes the original style.

If the configured style does not exist (e.g. its resource pack is not loaded), Gearscope shows the original style and
writes one warning to the log. The config value is kept, so the style comes back with its pack.

## File format

```json
{
  "name": "mypack.style.dark",
  "description": "mypack.style.dark.desc",
  "order": 50,
  "background": {
    "texture": "mypack:textures/gui/gearscope/dark_background.png",
    "width": 1440,
    "height": 810,
    "filter": "linear"
  },
  "slot": "mypack:textures/gui/gearscope/dark_slot.png",
  "slot_cosmetic": "mypack:textures/gui/gearscope/dark_slot_cosmetic.png",
  "slot_groups": { "inventory": "none", "crafting": "none" },
  "colors": {
    "tab_fill": "#F0221A20",
    "arrow": "#C99B78"
  },
  "slot_size": 22,
  "slot_cosmetic_tray": "mypack:textures/gui/gearscope/dark_slot_cosmetic_tray.png",
  "layout": {
    "inventory": { "x": 78 },
    "places": { "body_left_top": [102, 50] }
  }
}
```

| Key | Type | Default | Meaning |
|---|---|---|---|
| `name` | string | the id | Shown name: a translation key or plain text. |
| `description` | string | none | Shown below the name in the selection: a translation key or plain text. |
| `order` | int | 1000 | Position in the selection; lower first. The built-in styles use 10, 20, 30 and 40. |
| `background.texture` | texture location | `background` of `layout.json` | The background image. Without it the style uses the background from `layout.json` (that is what the original style does). |
| `background.width`, `background.height` | int | 1440, 810 | Real size of the texture in pixels. It is always drawn scaled to the screen size of `layout.json` (480 × 270). |
| `background.filter` | `linear` or `nearest` | `linear` | `linear` for painted images, `nearest` for pixel art (see below). |
| `slot` | texture location | `gearscope:textures/gui/slot.png` | Texture drawn under every visible slot (`slot_size` × `slot_size`). |
| `slot_cosmetic` | texture location | `gearscope:textures/gui/slot_cosmetic.png` | Texture of cosmetic slots (`slot_size` × `slot_size`); for groups that are `"none"` see `slot_cosmetic_tray`. |
| `slot_size` | even int, 18 to 32 | 18 | Edge length of `slot`, `slot_cosmetic` and the `slot_groups` textures (except `effects`), see [Slot size](#slot-size). |
| `slot_cosmetic_tray` | texture location | none | 18 × 18 texture of cosmetic slots whose group is `"none"` (a cell in a recessed field), see [Slot groups](#slot-groups). Without it those slots get `slot_cosmetic`. |
| `slot_groups` | object | none | A texture per group of places, or `"none"`, see below. |
| `colors` | object | original colors | Colors of the parts Gearscope draws itself, see below. |
| `layout` | object | none | Own positions for this style, same format as `layout.json`, see [Own positions](#own-positions-layout). |

A value that is missing, invalid or points to a texture that does not exist is reported in the log with the file name,
and the value of the original style is used instead. A file that is no valid JSON is reported and left out of the
selection.

## Textures

- **Background:** the screen is 480 × 270 GUI pixels. The built-in backgrounds are three times that size (1440 × 810), so
  they stay sharp at GUI scale 3. Any size works; it is scaled to the screen.
- **Slots:** `slot_size` × `slot_size` pixels (18 by default), drawn 1:1. The positions in `layout.json` are **item
  positions** (the 16 × 16 item); a slot texture is drawn centered on that, `(slot_size − 16) / 2` px left of and above it.
  At 18 that is 1 px, so the texture has a 1 px border around the item. In a 1440 × 810 background, an 18 px slot at item
  position (x, y) covers the pixels (3x − 3, 3y − 3) to (3x + 50, 3y + 50).
- Slot textures may be partly transparent; the background shows through.

### Slot size

The 18 × 18 cell of a slot is the area that is highlighted when the mouse is over it, and items fill 16 × 16 of it. A
frame drawn inside that cell lies under the hover highlight and right next to the item. With `slot_size` (an even number
from 18 to 32) the textures get bigger and reach outside the cell: at 22 a texture is drawn 3 px left of and above the item
position, so a 2 px frame sits just outside the 18 × 18 cell. Bigger slots need more room between places; move them with
`layout`. The effect tile frame (`effects`) and `slot_cosmetic_tray` always stay 18 × 18.

### Filter

`linear` blends neighbouring pixels when the background is scaled. That suits painted images. Pixel art drawn in 3 × 3
blocks (one GUI pixel = 3 × 3 texture pixels) stays sharper with `nearest` at every GUI scale, because every block maps to
whole screen pixels at GUI 1, 2, 3 and 4. Mixed images (pixel art with painted parts) look best with what suits the
bigger part. The built-in Vanilla and Ashen styles use `nearest`, Original and Hudscope `linear`.

### Slot groups

By default every place gets the `slot` texture. With `slot_groups` a style gives a group of places its own texture, or
`"none"` when the background already draws them (for example one recessed field for the whole inventory, like the
Hudscope style):

| Group | Places |
|---|---|
| `armor` | The four armor slots (and the cosmetic armor slots in their places) |
| `offhand` | The offhand slot |
| `places` | Accessory slots with a fixed place around the figure (and in the side strips, unless `strips` is set) |
| `strips` | Accessory slots in the side strips (places whose name starts with `strip_`); falls back to `places` when not set |
| `tab_slots` | Accessory slots in the group tabs below the figure |
| `inventory` | The 9 × 3 inventory |
| `hotbar` | The hotbar |
| `crafting` | The 2 × 2 crafting grid |
| `result` | The crafting result |
| `effects` | Frame of the effect tiles above the screen (effect display `TOP`); stretched to the tile size, 2 px edges |

Cosmetic slots use `slot_cosmetic` in the `slot_size`, whatever the texture of their group. In a group that is `"none"`
they use `slot_cosmetic_tray` if the style has one: an 18 × 18 cell drawn 1 px left of and above the item position, like a
tinted cell of the recessed field. Without it they get `slot_cosmetic` there too. (A frame of 22 px around every cell of
a recessed field would overlap the neighbours.)

Armor and offhand are their own groups (`armor`, `offhand`); the cosmetic armor slots belong to `armor`.

**Tip:** a frame looks best when it lies outside the 18 × 18 cell; otherwise the item and the hover highlight cover it.
Either make the slots bigger (`slot_size`, e.g. 22) and give them more room with `layout`, or draw the slots that stand in
rows as one recessed field in the background (group `"none"`) and use `slot_cosmetic_tray` for the cosmetic slots in it.
The Hudscope style does both: recessed fields for everything in rows, 22 px frames for the single places around the figure
and the crafting result.

## Own positions (`layout`)

A style can bring its own positions in a `layout` section. It has the same format as `layout.json`
([layout.md](layout.md)), and every section and key is optional. The positions of the Gearscope screen are put together
in this order:

1. the built-in defaults,
2. `layout.json` (the topmost resource pack wins, as before),
3. the `layout` of the active style.

So a style only lists what it moves; everything else keeps the value from `layout.json`, and a pack that changes
`layout.json` still changes every style that does not set those values itself. `places` works like in `layout.json`:
known places move (their order, which is the shift-click order, stays), new names are added and can be used in
`slot_places.json`.

Not taken from a style's `layout` (with a warning in the log): `screen` (the screen size is the same for all styles) and
`background` (a style has its own `background`). Invalid entries are reported with the file name of the style, and the
value from `layout.json` is kept.

The positions follow the style right away: switching the style while the Gearscope screen is open (settings screen,
style button, F3+T) moves every slot to its new place; items on the cursor, in the crafting grid and in the slots stay
where they are. The settings screen previews every style with its own positions.

## Colors

`"#RRGGBB"` (opaque) or `"#AARRGGBB"` (with alpha). Missing keys keep the original value. Tooltips are not part of a style:
they have the same dark background everywhere.

| Key | Original | Meaning |
|---|---|---|
| `tab_fill` | `#F0261A10` | Group tabs left of the inventory: fill |
| `tab_border` | `#FF82643E` | … border |
| `tab_selected_fill` | `#FF5C3E22` | … selected tab, fill |
| `tab_selected_border` | `#FFEBC373` | … selected tab, border |
| `tab_hover_fill` | `#F03A2818` | … tab under the mouse, fill |
| `arrow` | `#FFDCBE78` | Small arrows (tab scrolling, pages, crafting arrow) |
| `arrow_hover` | `#FFF5DCA0` | … under the mouse |
| `arrow_disabled` | `#FF5A4A36` | … disabled |
| `cosmetic_fill` | `#FF28120C` | Cosmetic button: fill |
| `cosmetic_border` | `#FFCDA55A` | … border |
| `cosmetic_active_fill` | `#FF3C2418` | … while cosmetic mode is on, fill |
| `cosmetic_active_border` | `#FFB48CDC` | … while cosmetic mode is on, border |
| `mod_button_fill` | `#FF28120C` | Buttons next to the cosmetic button (style button, other mods), the coin purse button and the buttons in its window: fill |
| `mod_button_border` | `#FFCDA55A` | … border |
| `mod_button_hover_fill` | `#FF3C2418` | … under the mouse, fill |
| `mod_button_hover_border` | `#FFF5DCA0` | … under the mouse, border |
| `popup_fill` | `#FF2A1A10` | Small windows Gearscope draws itself (the coin purse window): surface |
| `popup_border` | `#FFCDA55A` | … outer frame and pointer |
| `popup_light` | `#FF4A3018` | … inner edge, top and left |
| `popup_dark` | `#FF180D07` | … inner edge, bottom and right |
| `popup_field` | `#FF120A06` | … recessed number field, fill |
| `popup_field_dark` | `#FF0A0503` | … number field, edge top and left |
| `popup_field_light` | `#FF82643E` | … number field, edge bottom and right |
| `popup_text` | `#FFF0E0BC` | … numbers (drawn with a shadow) |
| `attr_text` | `#FF3A2414` | Attribute list: text (names, values without change) |
| `attr_header` | `#FF6E1C18` | … group headers, their arrow and line, the title |
| `attr_better` | `#FF1E641E` | … values better than the base value, beneficial effects, resistances |
| `attr_worse` | `#FFA01E1E` | … worse values, harmful effects |
| `attr_row_hover` | `#18000000` | … row under the mouse (also inactive tabs on the scroll) |
| `attr_scrollbar_track` | `#FFD8C8A4` | … scrollbar track |
| `attr_scrollbar_thumb` | `#FF6E4A2A` | … scrollbar thumb |
| `attr_scrollbar_thumb_light` | `#00000000` | … optional light top/left edge of the thumb (transparent = none) |
| `attr_scrollbar_thumb_dark` | `#00000000` | … optional dark bottom/right edge of the thumb (transparent = none) |
| `attr_checkbox` | `#FF6E1C18` | … "hide unchanged" checkbox |
| `scroll_tab_active_fill` | `#30FFFFFF` | Tabs on the scroll (Attributes / Resists / Effects): active tab, fill |
| `scroll_tab_active_border` | `#FF6E1C18` | … active tab, border |
| `scroll_tab_active_text` | `#FF6E1C18` | … active tab, text |
| `scroll_tab_inactive_fill` | `#14000000` | … other tabs, fill |
| `scroll_tab_inactive_border` | `#FF9A8466` | … other tabs, border |
| `scroll_tab_inactive_text` | `#FF6E5A44` | … other tabs, text (also "No active effects") |
| `badge_fill` | `#FF7A1E18` | Effect counter on the Effects tab: fill |
| `badge_text` | `#FFFFFFFF` | … text |
| `effect_tile_beneficial` | `#FF8CE08C` | Effect tiles above the screen (`TOP`): time of beneficial effects |
| `effect_tile_harmful` | `#FFFF7A6E` | … time of harmful effects |
| `effect_tile_neutral` | `#FFE6DCC8` | … time of neutral effects, level numeral |
| `effect_ambient` | `#FF5FB4DC` | Frame of beacon effects (tiles) |
| `effect_ambient_background` | `#605FB4DC` | Background of beacon effect icons (list) |

## Example pack

```
mypack/
  pack.mcmeta
  assets/mypack/gearscope/styles/dark.json
  assets/mypack/textures/gui/gearscope/dark_background.png      (1440 × 810)
  assets/mypack/textures/gui/gearscope/dark_slot.png                 (22 × 22, slot_size 22)
  assets/mypack/textures/gui/gearscope/dark_slot_cosmetic.png        (22 × 22)
  assets/mypack/textures/gui/gearscope/dark_slot_cosmetic_tray.png   (18 × 18)
  assets/mypack/lang/en_us.json   { "mypack.style.dark": "Dark", "mypack.style.dark.desc": "Black stone and gold" }
```

`pack.mcmeta` for Minecraft 1.21.1:

```json
{ "pack": { "pack_format": 34, "description": "My Gearscope style" } }
```

Tip: start from a screenshot of the original style at GUI scale 3 (480 × 270 GUI pixels = 1440 × 810 screen pixels in a
1440 × 810 area) and paint over it; then every place is where `layout.json` expects it. If your background needs other
positions, put them into the style's `layout` instead of changing `layout.json`, so the other styles stay as they are.
