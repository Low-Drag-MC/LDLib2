package com.lowdragmc.lowdraglib2.gui.ui.utils;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;

import java.util.function.BooleanSupplier;

/**
 * A look for something that costs too much to take every tick, such as whether what is edited still equals what was
 * saved: taken within a second of an input, and otherwise seldom enough to stay below a hundredth of the time.
 */
public final class CostlyCheck {
    private static final long SECOND = 1_000_000_000L;

    private long next = System.nanoTime();
    private long atRest = next;
    private long inputs;

    /** What {@code check} says, false when it is not its time. To be asked every tick. */
    public boolean run(ModularUI ui, BooleanSupplier check) {
        var now = System.nanoTime();
        if (now - next < 0 || ui.getInputCounter() == inputs && now - atRest < 0) return false;
        inputs = ui.getInputCounter();
        var found = check.getAsBoolean();
        var end = System.nanoTime();
        next = end + SECOND;
        atRest = end + Math.max(SECOND, 100 * (end - now));
        return found;
    }
}
