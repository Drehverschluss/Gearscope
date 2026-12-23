package com.drehverschluss.gearscope.compat.numismatic;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * A balance with one line per kind of coin. Only used for "Numismatic Overhaul: Neoforged": its own tooltip data splits
 * the coins into stacks of 64, which gets very long for a purse (its own purse button does not use it either).
 */
record CoinTooltip(long balance) implements TooltipComponent {
}
