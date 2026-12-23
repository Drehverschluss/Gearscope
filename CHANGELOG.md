# Changelog

## 0.6.0

NeoForge 1.21.1 · client & server

**Coin purse of Numismatic Overhaul**

- Gearscope now has the coin purse that Numismatic Overhaul adds to the vanilla inventory. Thanks to the player who asked for it!
- It works with both NeoForge ports, Numismatic Overhaul Reforged Again and Numismatic Overhaul: Neoforged, and looks and behaves the same with either one.
- The purse button sits at the top right of the niche, across from the cosmetic button. Hover over it to see your balance, and Shift + click it to store all coins and money bags from your inventory.
- A click opens a small window in the colors of your style. Pick how many gold, silver and bronze coins you want (hold Shift for steps of 10) and take them out, or hold Ctrl + Shift to take out everything.
- While the window is open, the accessory slots behind it are out of reach, so a click never hits a slot you can't see. They work again as soon as you close it.
- The purse needs Gearscope 0.6.0 on the client and the server. With an older version on one side you can still play together, only the button is missing.

**For style makers and modpacks**

- `"purse_button"` in `layout.json` and in the `"layout"` of a style moves the purse button. The window follows it.
- Eight new style colors for the window: `popup_fill`, `popup_border`, `popup_light`, `popup_dark`, `popup_field`, `popup_field_dark`, `popup_field_light` and `popup_text`. A style that leaves them out gets the colors of the original style.
- Format: [docs/layout.md](docs/layout.md) and [docs/styles.md](docs/styles.md).

## 0.5.1

NeoForge 1.21.1 · client & server

**Hudscope style reworked**

- The frames of the slots now lie outside the slots, so items and the highlight under the mouse no longer cover the bronze edge, and the slots at the edge of a field are as big as the ones in the middle.
- The side strips, the tab slots and the hotbar are recessed fields now, like the inventory.
- The crafting grid no longer sits on the copper corner of the frame.
- Slightly different arrangement: the places around the figure have a bit more room, the group tabs sit between the copper corners, and Polymorph's recipe button is right next to the crafting result.
- The other styles look exactly as before.

**For style makers**

- `"layout"` in a style file: a style can bring its own positions in the same format as `layout.json`. They are applied on top of `layout.json` and only for that style. When you switch styles with Gearscope open, every slot moves to its new place; nothing on your cursor, in the crafting grid or in your slots moves anywhere.
- `"slot_size"`: slot textures can be bigger than 18 × 18 (an even number up to 32) and are drawn centered on the slot, so a frame can lie outside the slot.
- `"slot_cosmetic_tray"`: an 18 × 18 texture for cosmetic slots inside a recessed field.
- New slot group `"strips"` for the two side strips; without it they keep using `"places"`.
- Format and tips: [docs/styles.md](docs/styles.md).
- F3+T no longer closes an open Gearscope screen; it moves the slots to the reloaded positions instead.

No network changes: 0.5.1 works together with a 0.4.0 or 0.5.0 server or client.

## 0.5.0

NeoForge 1.21.1 · client & server

**Styles**

- Gearscope now comes in four looks you can switch in game, without a restart: Original (wood, leather and parchment), Hudscope (dark stone and copper, with the inventory and crafting grid as one recessed field), Vanilla (grey like the vanilla containers) and Ashen (ashen grey with grids, inspired by the resource pack Ashen 16x by Aim__Boot).
- The Vanilla style is for everyone who asked in the CurseForge comments for a Gearscope that looks like the normal Minecraft screens.
- New settings screen (Mods → Gearscope → Config): every style as a card with a small preview, name and description. A click switches the style at once and saves it.
- New style button with a little palette next to the cosmetic button. It opens the settings screen and brings you back to Gearscope afterwards, with everything still in place: the item on your cursor, the crafting grid and its result. You can hide the button in the settings.
- "All settings …" in the settings screen opens NeoForge's config screen for everything else.

**For modpacks and resource packs**

- Styles are data-driven: a resource pack can add its own style with a file `assets/<namespace>/gearscope/styles/<name>.json` (background, slot textures, colors), and it shows up in the selection. A pack can also replace one of the built-in styles. Format: [docs/styles.md](docs/styles.md).
- A style can give groups of places (armor, inventory, hotbar, crafting grid …) their own slot texture or none at all, when the background already draws them.
- Every color Gearscope draws itself (tabs, arrows, buttons, the attribute list) belongs to the style now.
- New client options in `[style]`: `style` (the active style, default `gearscope:original`) and `showStyleButton` (default on).
- Resource packs that replace Gearscope's old textures (`textures/gui/background.png`, `slot.png`, `slot_cosmetic.png`) still work; they change the Original style. The `background` section of `layout.json` still applies to the Original style.
- If the chosen style is missing (e.g. its resource pack is off), Gearscope shows the Original style, writes one warning to the log and keeps the setting.

No network changes: 0.5.0 works together with a 0.4.0 server or client.

## 0.4.0

NeoForge 1.21.1 · client & server

**Important: 0.4.0 is needed on both the client and the server. Older versions cannot connect to 0.4.0, so update both sides together.**

**Real damage reduction**

- The resistance rows now include your protection enchantments: Protection, Fire, Blast and Projectile Protection, Feather Falling, Spell Power's Magic Protection and any other enchantment that gives protection points. If you have more points than the game counts, the tooltip says so, e.g. "48 points (max 34)".
- The Resistance effect (potions, beacons) counts as well.
- New armor block in the tooltip: armor helps less the bigger the hit, so a small table shows what it does against hits of a quarter, half and all of your max health, together with the total reduction.
- Where armor doesn't help (falling, burning, magic, spells), the tooltip says so.
- The values use the formulas of your server, including the ones Apothic Attributes changes.
- The sources are listed in the order the game applies them.
- Spell Engine's "Damage Taken" is now also correct without Apothic Attributes.

**Config and modpacks**

- New client options in `[resistances]`: `showArmor` (armor in the tooltip, on by default) and `armorHits` (the example hits as shares of your max health, default 0.25, 0.5 and 1.0).
- New optional lang key `gearscope.resist.<id>.armor_note`: your own text instead of "Armor doesn't help here" for a single row.
- The built-in Magic description no longer mentions armor, because the tooltip now has its own line for it. Packs that override `gearscope.resist.magic.desc` can drop that sentence too.

## 0.3.1

NeoForge 1.21.1 · client & server

**Resistance tooltip**

- The tooltip of the resistance rows has a new, tidier layout: icon, name and total at the top, then a short description, the sources and the calculation, separated by thin lines.
- Every source has its own line with the item (or attribute icon), the slot, the affix or gem name and its share on the right.
- Reductions on items in accessory slots are dimmed and marked as "accessory slot, not counted".
- The formula is replaced by a simple chain that shows what is left of 100 damage after each source, e.g. "100 damage → 80 → 72 → 66.2".
- Groups such as "Spells" list their schools with icons.
- Green and red values are now easy to read on the dark tooltip background, and the descriptions are shorter.

## 0.3.0

NeoForge 1.21.1 · client & server

**Resistances (new)**

- New resistance display: the total damage reduction per damage type — Physical, Projectile, Fire, Explosion, Lightning, Fall, Magic and, with Spell Power, Spells.
- Calculated like the server applies it: reductions multiply (10 % + 8 % + 5 % = 21.3 %, not 23 %).
- Sources: Apotheosis damage reduction affixes and gems (also custom affixes of that type from datapacks), Spell Power's spell resistance, the vanilla fall damage multiplier and Spell Engine's "Damage Taken".
- The spell schools are combined into one "Spells" row and only listed separately when their values differ. They are read from the tag `spell_power:all`, so schools of add-ons (e.g. Water, Earth, Air, Nature from More RPG Library) show up automatically.
- Icons for the rows: the matching attribute icon from attribute icon resource packs (like in the attribute list), otherwise an item or effect icon.
- Tooltip per row: what it covers, every source with its share (e.g. "Chestplate – Runed: 10 %") and how they combine. Apotheosis reductions on items in accessory slots are listed in grey because Apotheosis does not apply them there.
- Updates live while you change gear.
- Client config `[resistances]`: `display` (a "Resists" tab (default), a "Resistances" group at the top of the scroll, or off), `showZero`, `showAllSchools` (always list the spell schools separately), `attributesInResists` (show resistance attributes only there, in both places or only in the attribute list).

**Tabs**

- The tabs at the top of the scroll are now ordered Attributes | Resists | Effects and fill the whole width.
- When they don't fit as text, the active tab shows icon and name, the others only their icon (sword, shield, potion; name on hover). Client option `[layout] tabStyle` (AUTO / TEXT / ICONS).
- The tab bar is 2 px taller so the icons are easier to recognize.

**Mod compatibility**

- Apotheosis (8.9.0+), Spell Power (1.6.0+) and Spell Engine (1.10.9+): optional resistance sources.
- RarityCore: Gearscope's icons (tabs, resistance rows) are drawn without the rarity background; real item slots keep it.

**For modpacks**

- New `resistances.json`: rows, damage types, groups (also filled from a damage type tag, with exclusions), an icon per row, attribute sources and accessory slot handling — see the [resistance docs](docs/resistances.md).
- `layout.json`: tab order (`tab_order`), tab icons (item or texture) and icon tab widths, icon size. New defaults `tab_height` 14 and `list_y` 42; packs with their own values keep them.
- The resistance descriptions are neutral lang keys that packs can override to explain their own setup.

## 0.2.0

NeoForge 1.21.1 · client & server

**Active effects**

- Active effects (potions, buffs) on the Gearscope screen: icon, name with level, remaining time (∞ for infinite effects), green for beneficial and red for harmful effects, tooltip with an optional description from resource packs.
- Three display modes in the client config (`[effects] display`): "Attributes" / "Effects" tabs in the attribute scroll with an effect counter (default), an "Effects" group at the top of the scroll, or a row of tiles above the frame (falls back to the tabs if there is not enough room); or off.

**Controls**

- The Gearscope key now also closes Gearscope again (before, only Esc did), but not while a text field has focus.
- New client option `closeContainersWithKey` (off by default): the Gearscope key also closes other container screens such as chests, furnaces and backpacks, like the vanilla inventory key. Useful when Gearscope is bound to E and the vanilla inventory to another key (e.g. Shift+E).

**Mod compatibility**

- Better Party: its party button now also appears in Gearscope (next to the cosmetic button) and opens the party screen.
- Quark: right-clicking a shulker box in the inventory or hotbar opens it in Gearscope too (Quark's config switches apply).
- Accessorify: right-clicking a shulker box in the shulker slot or an equipped ender chest opens it.
- Closing a backpack, shulker box, ender chest or the party screen opened from Gearscope returns to Gearscope.

**For modpacks**

- New row for buttons of other mods next to the cosmetic button (`mod_buttons` in layout.json).
- The attribute scroll's tabs, the effect tiles and the effect rows are configurable in layout.json.

## 0.1.0

NeoForge 1.21.1 · client & server

**Initial release**

- RPG character screen as an alternative to the vanilla inventory, opened with its own key (unbound by default).
- Real player model on a pedestal, armor, off hand, full inventory, hotbar and 2×2 crafting.
- Accessories slots placed around the character in four rows (two-slot types on both sides), remaining slots in group tabs (scrollable with the mouse wheel); cosmetic mode including cosmetic armor.
- "Show on character" switch on every accessory slot, like in Accessories' own screen.
- Unused accessory slot types are hidden like in Accessories (wildcard items that fit every slot are ignored by default; slots holding an item always stay visible).
- Attribute scroll with groups, live values, colors, icons, collapsible groups and "hide unchanged"; own hidden attributes list; Apothic Attributes tooltip when installed.
- Compatibility: Accessories (and Curios via the compat layer), Apothic Attributes, JEI, Polymorph, Sophisticated Backpacks, Mouse Tweaks, Inventory Sorter.
- Data-driven layout, slot placement and attribute groups (resource packs).
- Automatic GUI scaling when the screen doesn't fit the window.
