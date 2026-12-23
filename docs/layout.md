# Gearscope screen layout (`layout.json`)

All positions of the Gearscope screen are read from
`assets/gearscope/gearscope/layout.json`. The mod ships this file with the default
layout; resource packs can override it like any other asset.

## Rules

- All coordinates are GUI pixels relative to the top-left corner of the screen panel
  (default panel size 480x270). Slot coordinates are the top-left corner of the 16x16 item area.
- Every section and every key is optional. Missing entries keep the built-in default,
  so a pack only needs to list the values it changes.
- Invalid entries (wrong type, negative values, wrong array length) are logged as a warning
  with the entry path (e.g. `player.scale`) and the default is used instead.
- Reloading resources (F3+T) re-reads the file. An open Gearscope screen moves its slots
  to the new positions; items on the cursor and in the crafting grid stay where they are.
- A style can bring its own positions (a `layout` section in its style file, applied on
  top of this file); see [styles.md](styles.md#own-positions-layout).
- Slot places defined under `places` can be referenced by name in `slot_places.json`.
  A pack can move existing places or add new ones; unknown place names in
  `slot_places.json` are skipped with a single warning.
- A place that no slot uses is not drawn at all.

## Default places

The niche around the figure has four rows with an inner and an outer column on both sides.

| Place | Position `[x, y]` | Default slot type |
|---|---|---|
| `body_left_outer_top`, `body_left_top`, `body_right_top`, `body_right_outer_top` | `[81, 52]`, `[103, 52]`, `[183, 52]`, `[205, 52]` – shoulders | necklace, cape (inner); outer places free |
| `body_left_outer_mid`, `body_left_mid`, `body_right_mid`, `body_right_outer_mid` | `[81, 72]`, `[103, 72]`, `[183, 72]`, `[205, 72]` – hands | hand (outer), ring (inner) |
| `body_left_outer_waist`, `body_left_waist`, `body_right_waist`, `body_right_outer_waist` | `[81, 92]`, `[103, 92]`, `[183, 92]`, `[205, 92]` – waist | charm (outer), belt (inner) |
| `body_left_outer_low`, `body_left_low`, `body_right_low`, `body_right_outer_low` | `[81, 112]`, `[103, 112]`, `[183, 112]`, `[205, 112]` – feet | anklet (outer), shoes (inner) |
| `strip_left_6` | `[27, 114]` – bottom of the left strip, below the offhand | back |
| `strip_right_1` … `strip_right_6` | `[256, 24]` … `[256, 114]` – right strip, top to bottom | hat, face, wrist; `strip_right_4` to `strip_right_6` are free |

Slot types with two slots take their places in list order, e.g. `"shoes": ["body_left_low", "body_right_low"]`.
Shift-click fills accessory slots in the order of `places`: the body places row by row (top, mid, waist, low),
then the strips, then the tabs. Places added by a resource pack come after the built-in ones.

## Example: move the inventory 10 px to the right

```json
{
  "inventory": { "x": 87 }
}
```

## Sections and keys

| Section | Key | Type | Meaning |
|---|---|---|---|
| `screen` | `width`, `height` | int | Logical panel size. Gearscope lowers the GUI scale while the screen is open if this size does not fit (client config `autoScale`). |
| `background` | `texture` | resource location | Background texture of every style without its own background, i.e. of the original style (see [styles.md](styles.md)). |
| | `texture_width`, `texture_height` | int | Real texture size; it is drawn scaled to the panel size. |
| `armor` | `x` | int | X of the armor column. |
| | `y` | int[4] | Y of head, chest, legs, feet slots. |
| `offhand` | `x`, `y` | int | Offhand slot. |
| `inventory` | `x` | int | X of the first inventory column. |
| | `row_y` | int[3] | Y of the three main inventory rows. |
| | `slot_step` | int | Distance between slot columns (also used by the hotbar). |
| `hotbar` | `y` | int | Y of the hotbar. |
| `crafting` | `x`, `y` | int[2] | Columns and rows of the 2x2 crafting grid. |
| | `result_x`, `result_y` | int | Crafting result slot. |
| | `arrow_y` | int | Y of the arrow between grid and result. |
| `places` | `<name>` | int[2] | Named slot places `[x, y]` used by `slot_places.json`. |
| `tabs` | `x`, `y`, `step`, `width`, `height` | int | Accessory category tabs (vertical list). |
| | `visible` | int | Number of tabs shown at once. |
| | `scroll_up_y`, `arrow_width`, `arrow_height` | int | Tab scroll arrows. |
| `tab_slots` | `x` | int[] | Columns of the slots of the selected tab. |
| | `y`, `step`, `rows` | int | First row, row distance and rows per page. |
| | `page_prev_x`, `page_next_x` | int | Page arrows. |
| `cosmetic_button` | `x`, `y`, `size` | int | Cosmetic toggle button. |
| `purse_button` | `x`, `y`, `size` | int | Coin purse button (only with Numismatic Overhaul installed), by default at the top right of the niche, mirrored to the cosmetic button. Its window opens 4 px below the button, right-aligned with it (56 × 69 px); it stays inside the panel, and without room below it opens above the button. |
| `recipe_button` | `x`, `y`, `size` | int | Polymorph's recipe selection button (only with Polymorph installed). |
| `mod_buttons` | `x`, `y` | int | First button of other mods (e.g. Better Party's party button); more follow to the right. |
| | `size`, `step` | int | Button size and distance from one button to the next. |
| `player` | `center_x` | int | Horizontal center of the player figure. |
| | `feet_y` | int | Y where the feet of the figure stand. |
| | `scale` | int | Render scale of the figure. |
| | `box_width`, `box_height` | int | Size of the render box (mouse follow area), centered on the figure. |
| | `y_offset` | float | Vertical render offset passed to the vanilla entity renderer. |
| `attributes` | `x1`, `y1`, `x2`, `y2` | int | Attribute panel bounds. |
| | `list_y` | int | Y where the scrollable list starts (default 42: below the 14 px tab bar at `y1` 27, plus 1 px). |
| | `checkbox_size`, `scrollbar_width`, `header_height`, `row_height`, `group_gap`, `icon_size` | int | Attribute list metrics. |
| | `tab_width`, `tab_height`, `tab_gap` | int | Tabs at `x1`, `y1` (effect or resistance display `SCROLL_TAB`). The tabs always fill the width from `x1` up to the "Hide unchanged" checkbox. `tab_width` is the minimum width a text tab needs: if the equal share of every tab is at least `tab_width` and every name fits, all tabs show text. |
| | `tab_order` | string[] | Order of the tabs: `attributes`, `resistances`, `effects` (default in this order). Tabs whose display is not `SCROLL_TAB` are skipped. The same order applies to the "Resistances" and "Effects" groups at the top of the scroll (display `SCROLL_GROUP`). Unknown ids are ignored, missing ones appended at the end (each with a warning). |
| | `tab_icons` | object | Per tab (`attributes`, `effects`, `resistances`): either `{ "item": "<item id>", "width": <int> }` or `{ "texture": "<texture path>", "width": <int> }`; if both are set, `texture` wins (with a warning in the log). Items are drawn as plain icons (GuiGraphics.renderItem, without item decorations, so mods such as RarityCore do not add a rarity background); a potion item without contents is shown as a healing potion so the bottle is colored. Textures are drawn as they are, stretched to `tab_icon_size`. Icons are drawn in full color on active and inactive tabs. When the text tabs do not fit, the active tab shows its icon plus its name and gets the remaining width; the other tabs only show the icon and are `width` wide. With client config `[layout] tabStyle = "ICONS"` all tabs show only the icon and share the width evenly (`width` is not used). Defaults: `minecraft:iron_sword`, `minecraft:potion`, `minecraft:shield`; width 24. |
| | `tab_icon_size` | int | Size of the icon inside a tab (default 12; it should be at most `tab_height` - 2). |
| `effects` | `tile_width`, `tile_height`, `tile_gap` | int | Effect tiles above the frame (effect display `TOP`). |
| | `frame_gap` | int | Space between the frame and the lowest tile row. |
| | `tile_icon_size` | int | Icon size inside a tile. |
| | `row_height` | int | Height of an effect row in the "Effects" tab (rows in the "Effects" group use `attributes.row_height`). |
