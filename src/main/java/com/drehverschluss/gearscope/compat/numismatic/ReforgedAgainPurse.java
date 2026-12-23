package com.drehverschluss.gearscope.compat.numismatic;

import com.drehverschluss.gearscope.core.CoinPurse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import tallestred.numismaticoverhaul.cap.CurrencyHolder;
import tallestred.numismaticoverhaul.config.NOClientConfig;
import tallestred.numismaticoverhaul.currency.Currency;
import tallestred.numismaticoverhaul.currency.CurrencyConverter;
import tallestred.numismaticoverhaul.currency.CurrencyHelper;
import tallestred.numismaticoverhaul.item.CurrencyTooltipData;

/** "Numismatic Overhaul Reforged Again". Only loaded when that port is installed. */
final class ReforgedAgainPurse implements CoinPurse {
    @Override
    public long balance(Player player) {
        return CurrencyHolder.getValue(player);
    }

    @Override
    public void modify(ServerPlayer player, long delta) {
        CurrencyHolder.modify(player, delta);
    }

    @Override
    public void sync(ServerPlayer player) {
        // This port only tells the client about changes, never on login; setting the same value sends it.
        CurrencyHolder.setValue(player, CurrencyHolder.getValue(player));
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
        return new CurrencyTooltipData(balance, -1L);
    }

    @Override
    public int goldColor() {
        return Currency.GOLD.getNameColor();
    }

    @Override
    public boolean buttonEnabled() {
        // The client option "purse" (the port itself declares it but does not use it).
        return NOClientConfig.CLIENT.example.get();
    }
}
