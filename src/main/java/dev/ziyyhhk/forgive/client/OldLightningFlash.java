package dev.ziyyhhk.forgive.client;

import java.util.Random;

/**
 * Beta 1.7.3 lightning timing: a bolt flashes two to four times, each
 * flash lasts two ticks, and the next flash starts at most nine ticks
 * after the previous one ends. The sky is bright on every tick of a
 * flash; between flashes it fades back.
 */
final class OldLightningFlash {
    private static final int MIN_FLASHES = 2;
    private static final int MAX_FLASHES = 4;
    private static final int FLASH_TICKS = 2;
    private static final int MAX_GAP_TICKS = 8;

    private final Random random;
    private int flashesRemaining;
    private int flashTicksLeft;
    private int gapTicks;
    private boolean active;

    OldLightningFlash(Random random) {
        this.random = random;
    }

    void start() {
        flashesRemaining = MIN_FLASHES + random.nextInt(MAX_FLASHES - MIN_FLASHES + 1);
        flashTicksLeft = FLASH_TICKS;
        gapTicks = 0;
        active = true;
    }

    void reset() {
        active = false;
        flashesRemaining = 0;
        flashTicksLeft = 0;
        gapTicks = 0;
    }

    boolean isActive() {
        return active;
    }

    /**
     * Advances one tick. Returns true while a flash is visible.
     *
     * @param boltPresent whether the lightning bolt entity is still loaded
     */
    boolean tick(boolean boltPresent) {
        if (!active) {
            return false;
        }
        if (!boltPresent) {
            reset();
            return false;
        }
        if (flashTicksLeft > 0) {
            flashTicksLeft--;
            if (flashTicksLeft == 0) {
                flashesRemaining--;
                if (flashesRemaining <= 0) {
                    active = false;
                    return true;
                }
                gapTicks = random.nextInt(MAX_GAP_TICKS + 1);
            }
            return true;
        }
        if (gapTicks > 0) {
            gapTicks--;
            return false;
        }
        // This tick is the first tick of the new flash.
        flashTicksLeft = FLASH_TICKS - 1;
        return true;
    }
}