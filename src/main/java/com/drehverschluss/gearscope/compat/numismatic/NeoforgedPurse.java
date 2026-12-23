package com.drehverschluss.gearscope.compat.numismatic;

import com.drehverschluss.gearscope.core.CoinPurse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import notsosig.numismaticoverhaul.cap.CurrencyHolderAttacher;
import notsosig.numismaticoverhaul.currency.Currency;
import notsosig.numismaticoverhaul.currency.CurrencyConverter;
import notsosig.numismaticoverhaul.currency.CurrencyHelper;

/** "Numismatic Overhaul: Neoforged". Only loaded when that port is installed. */
final class NeoforgedPurse implements CoinPurse {
    @Override
    public long balance(Player player) {
        return CurrencyHolderAttacher.getCurrencyHolder(player).getValue();
    }

    @Override
    public void modify(ServerPlayer player, long delta) {
        CurrencyHolderAttacher.getCurrencyHolder(player).modify(delta, player);
    }

    @Override
    public void sync(ServerPlayer player) {
        CurrencyHolderAttacher.getCurrencyHolder(player).sync(player);
    }

    @Override
    public long takeCoins(ServerPlayer player) {
        return CurrencyHelper.getMoneyInInventory(player, true);
    }

    @Override
    public void giveCoins(ServerPlayer player, long amount) {
        for (ItemStack stack : CurrencyConverter.getAsValidStacks(amount)) {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    @Override
    public TooltipComponent tooltip(long balance) {
        return new CoinTooltip(balance);
    }

    @Override
    public int goldColor() {
        return Currency.GOLD.getNameColor();
    }
}
