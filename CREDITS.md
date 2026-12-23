# Credits

## Gearscope

Gearscope by Drehverschluss, licensed under the [MIT License](LICENSE). The license text is also in the root of the mod jar.

Parts of the code are adapted from other MIT-licensed mods (Apothic Attributes, Accessories). Their copyright notices and full license texts are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), which is also included in the mod jar.

## Assets

- The background of the character screen (wooden frame, niche with pedestal, scroll) is my own work.
- The mod logo is my own work. Its frame and magnifying glass are the same as in the logos of my mods Perilscope, Packscope and Statscope, so they belong together.
- The slot frames (`slot.png`, `slot_cosmetic.png`) and the fallback tab icon (`tab_unknown.png`) are my own work, made for Gearscope.
- The backgrounds of the styles Hudscope, Vanilla and Ashen (`textures/gui/styles/`) and their slot textures are my own work. The painted parts (stone niche, the Ashen scroll) were made with Dream Lab, the rest is drawn by my own scripts.
- The Ashen style is inspired by the resource pack **Ashen 16x** by Aim__Boot: only its color palette and the way its containers are built served as a model. No file of Ashen 16x is used or shipped.
- The style button icon (`style_button.png`, palette and brush) is my own work, drawn by a script.
- The tab icons (sword, shield, potion) and the fallback icons of the resistance rows are vanilla items, drawn at runtime. Attribute icons come from attribute icon resource packs installed by the player; Gearscope ships none of them.
- With Better Party installed, its party button is drawn with Better Party's own textures, loaded from Better Party at runtime; Gearscope does not ship any of them.
- With Numismatic Overhaul installed, the bag and coin icons of the coin purse are the mod's own textures, loaded from it at runtime; Gearscope does not ship any of them. The window around them is drawn by Gearscope.

## Inspiration

Inspired by **Character Not Container** by CappleApple (idea only, no code used).

## Mods Gearscope works with (not bundled)

All of them are optional. Gearscope is compiled against some of them (`compileOnly`, from public Maven repositories) and only touches them when they are installed; the others are reached through reflection or their own messages. No code of these mods is bundled, and Gearscope is not made by or affiliated with their authors. Code adapted from MIT-licensed mods is listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

| Mod | Author | License (from the jar) | What Gearscope uses |
|---|---|---|---|
| [Accessories](https://github.com/wisp-forest/accessories) | Blodhgarm, chyzman, Dr.Zeal | MIT | accessory slots, cosmetic slots, slot groups (cosmetic slot handling adapted, see notices) |
| [Curios API](https://github.com/TheIllusiveC4/Curios) | C4 | LGPL-3.0-or-later | Curios items show up in Accessories slots through Accessories' compatibility layer |
| [Apothic Attributes](https://github.com/Shadows-of-Fire/Apothic-Attributes) | Shadows_of_Fire | MIT | attribute tooltip and value colors (adapted, see notices), hidden attributes |
| [Apotheosis](https://github.com/Shadows-of-Fire/Apotheosis) | Shadows_of_Fire | MIT (code) / All Rights Reserved (assets) | damage reduction affixes and gems as resistance sources |
| Spell Power / Spell Engine | Daedelus | GPL-3.0 | spell resistance and "Damage Taken" as resistance sources (reflection) |
| [JEI](https://github.com/mezz/JustEnoughItems) | mezz | MIT | moving recipes into the 2×2 crafting grid |
| [Polymorph](https://github.com/illusivesoulworks/polymorph) | Illusive Soulworks | LGPL-3.0-or-later | recipe selection button |
| Sophisticated Backpacks | P3pp3rF1y, Ridanisaurus | All Rights Reserved | opening backpacks from Gearscope slots with the mod's own open message |
| Quark | Vazkii, WireSegal, MCVinnyq, Sully | see the license linked in the jar | opening shulker boxes in place |
| Accessorify | pajic | MIT | opening the shulker box and ender chest accessory slots |
| Better Party | MrStilu2k6 | All Rights Reserved | party button in Gearscope's mod button row |
| [Numismatic Overhaul Reforged Again](https://modrinth.com/mod/numismatic-overhaul-reforged-again) | TallestRed, Nyfaria (Forge port), glisco, Pois1x, Noaaan (original mod) | MIT | coin purse: balance, coins, bag and coin icons |
| [Numismatic Overhaul: Neoforged](https://github.com/NotSosig69/Numismatic-Overhaul-Neoforged) | Sosig, TallestRed, Nyfaria (earlier ports), glisco, Pois1x, Noaaan (original mod) | MIT | the same for the other port |
| Inventory Sorter | cpw | GPLv3 | which slots are sorted (slot blacklist message) |
| Mouse Tweaks | Ivan Molodetskikh (YaLTeR) | BSD-3-Clause | annotation that turns its wheel tweak off on the Gearscope screen |

## License

Gearscope is licensed under the MIT License, see [LICENSE](LICENSE). The names of other mods and games belong to their owners.
