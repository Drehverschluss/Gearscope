package com.drehverschluss.gearscope.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * The coin purse of another mod (Numismatic Overhaul), set in {@link GearscopeServices} when a supported port is
 * installed. Only the raw operations differ between the ports; the button, the window, the payload and every check
 * (see PurseActionHandler) exist once. All amounts are in the smallest coin (bronze).
 */
public interface CoinPurse {
    /** Value of one coin: 100 bronze are a silver coin, 100 silver a gold coin. */
    long BRONZE = 1L;
    long SILVER = 100L;
    long GOLD = 10_000L;

    /** The money in the purse, on both sides (the client knows what the server last sent). */
    long balance(Player player);

    /**
     * Adds {@code delta} (negative: removes it), tells the client and shows the port's usual message. A port can have an
     * upper limit, so the balance may grow by less than {@code delta}.
     */
    void modify(ServerPlayer player, long delta);

    /** Sends the balance to the client. */
    void sync(ServerPlayer player);

    /** Removes every coin and money bag from the player's inventory and returns what they were worth. */
    long takeCoins(ServerPlayer player);

    /** Puts {@code amount} into the inventory as coins; what does not fit is dropped at the player's feet. */
    void giveCoins(ServerPlayer player, long amount);

    /** Client: the balance with coin icons, for a tooltip. */
    TooltipComponent tooltip(long balance);

    /** Client: the color the port gives to gold (title of the purse tooltip). */
    int goldColor();

    /** Client: whether the port's own setting wants a purse button. */
    default boolean buttonEnabled() {
        return true;
    }
}
