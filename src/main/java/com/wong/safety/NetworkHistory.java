package com.wong.safety;

import net.minecraft.client.Minecraft;

import java.util.Arrays;

/** 轻量采样上行包速率，用于性能卡带宽图中的青色折线。 */
final class NetworkHistory {
    private static final int CAPACITY = 60;
    private static final int SAMPLE_TICKS = 20;
    private static final int[] UPLOAD = new int[CAPACITY];
    private static int size;
    private static int tickCounter;

    private NetworkHistory() {
    }

    static synchronized void tick(Minecraft client) {
        if (client == null || client.getConnection() == null) {
            return;
        }
        if (++tickCounter < SAMPLE_TICKS) {
            return;
        }
        tickCounter = 0;
        int value = Math.round(PerformanceSnapshot.sentPackets(client));
        if (size < CAPACITY) {
            UPLOAD[size++] = value;
        } else {
            System.arraycopy(UPLOAD, 1, UPLOAD, 0, CAPACITY - 1);
            UPLOAD[CAPACITY - 1] = value;
        }
    }

    static synchronized int[] snapshot() {
        return Arrays.copyOf(UPLOAD, size);
    }

    static synchronized int last() {
        return size == 0 ? 0 : UPLOAD[size - 1];
    }

    static synchronized void reset() {
        Arrays.fill(UPLOAD, 0);
        size = 0;
        tickCounter = 0;
    }
}
