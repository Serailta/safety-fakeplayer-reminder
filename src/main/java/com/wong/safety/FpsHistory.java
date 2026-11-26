package com.wong.safety;

import net.minecraft.client.Minecraft;

/** 记录最近 60 秒的平均帧率，避免只显示打开界面时的瞬时值。 */
final class FpsHistory {
    private static final int CAPACITY = 60;
    private static final int SAMPLE_TICKS = 20;
    private static final int[] SAMPLES = new int[CAPACITY];
    private static int size;
    private static int head;
    private static int tickCounter;

    private FpsHistory() {
    }

    private static boolean testing;

    static synchronized void beginTest() {
        reset();
        testing = true;
    }

    static synchronized void endTest() {
        testing = false;
    }

    static synchronized void tick(Minecraft client) {
        if (!testing || client == null || client.player == null) {
            return;
        }
        if (++tickCounter < SAMPLE_TICKS) {
            return;
        }
        tickCounter = 0;
        SAMPLES[head] = Math.max(0, client.getFps());
        head = (head + 1) % CAPACITY;
        if (size < CAPACITY) {
            size++;
        }
    }

    static synchronized int average(Minecraft client) {
        if (size == 0) {
            return client == null ? 0 : client.getFps();
        }
        long sum = 0;
        for (int i = 0; i < size; i++) {
            sum += SAMPLES[i];
        }
        return (int) Math.round(sum / (double) size);
    }

    static synchronized int[] snapshot() {
        int[] out = new int[size];
        for (int i = 0; i < size; i++) {
            out[i] = SAMPLES[i];
        }
        return out;
    }

    static synchronized void reset() {
        java.util.Arrays.fill(SAMPLES, 0);
        size = 0;
        head = 0;
        tickCounter = 0;
        testing = false;
    }
}
