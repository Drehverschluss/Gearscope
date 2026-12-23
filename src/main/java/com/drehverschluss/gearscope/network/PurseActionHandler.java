package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.core.CoinPurse;
import com.drehverschluss.gearscope.core.GearscopeServices;
import com.drehverschluss.gearscope.menu.GearscopeMenu;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server side of the coin purse, the same for every port: checks the request and moves the money. Like in the original
 * only coins and money bags in the player inventory count, not the ones on the cursor or in the crafting grid.
 */
final class PurseActionHandler {
    private PurseActionHandler() {
    }

    static void handle(PurseActionPayload payload, ServerPlayer player) {
        CoinPurse purse = GearscopeServices.coinPurse();
        if (purse == null || !player.isAlive() || !(player.containerMenu instanceof GearscopeMenu)) {
            return;
        }
        long balance = purse.balance(player);
        switch (payload.action()) {
            case STORE_ALL -> store(purse, player, balance);
            case EXTRACT -> extract(purse, player, balance, payload.amount());
            case EXTRACT_ALL -> extract(purse, player, balance, balance);
        }
    }

    private static void store(CoinPurse purse, ServerPlayer player, long balance) {
        long taken = purse.takeCoins(player);
        if (taken <= 0) {
            return;
        }
        purse.modify(player, taken);
        // A port can cap the purse and would swallow the rest. Compared with the balance before, so nothing is lost
        // either when the purse already held more than a cap that was lowered later.
        long rest = balance + taken - purse.balance(player);
        if (rest > 0) {
            purse.giveCoins(player, rest);
        }
    }

    private static void extract(CoinPurse purse, ServerPlayer player, long balance, long amount) {
        // The amount comes from the client: a negative one would add money.
        if (amount <= 0 || amount > balance) {
            return;
        }
        purse.giveCoins(player, amount);
        purse.modify(player, -amount);
    }
}
