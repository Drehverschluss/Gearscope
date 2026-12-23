package com.drehverschluss.gearscope.compat.numismatic;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.core.CoinPurse;
import com.drehverschluss.gearscope.core.GearscopeServices;
import javax.annotation.Nullable;

/**
 * Numismatic Overhaul integration: its coin purse on the Gearscope screen. Two NeoForge ports share the mod ID but not
 * their packages, so the port is recognized by a class that only it has, and only the {@link CoinPurse} for that port is
 * ever loaded. With any other port there is no purse button.
 */
public final class NumismaticCompat {
    public static final String MOD_ID = "numismaticoverhaul";
    public static final String REFORGED_AGAIN_CLASS = "tallestred.numismaticoverhaul.cap.CurrencyHolder";
    public static final String NEOFORGED_CLASS = "notsosig.numismaticoverhaul.cap.CurrencyHolderAttacher";

    private NumismaticCompat() {
    }

    public static void init() {
        CoinPurse purse = detect(REFORGED_AGAIN_CLASS, NEOFORGED_CLASS);
        if (purse == null) {
            Gearscope.LOGGER.info("Numismatic Overhaul: unknown port, no purse button on the Gearscope screen");
            return;
        }
        Gearscope.LOGGER.info("Numismatic Overhaul: found the port \"{}\"", purse instanceof ReforgedAgainPurse
                ? "Numismatic Overhaul Reforged Again" : "Numismatic Overhaul: Neoforged");
        GearscopeServices.setCoinPurse(purse);
    }

    /** The purse of the installed port, or null if neither class exists. */
    @Nullable
    static CoinPurse detect(String reforgedAgainClass, String neoforgedClass) {
        if (exists(reforgedAgainClass)) {
            return new ReforgedAgainPurse();
        }
        if (exists(neoforgedClass)) {
            return new NeoforgedPurse();
        }
        return null;
    }

    /** Looks a class up without initializing it (this runs before the other mod is set up). */
    private static boolean exists(String className) {
        try {
            Class.forName(className, false, NumismaticCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
