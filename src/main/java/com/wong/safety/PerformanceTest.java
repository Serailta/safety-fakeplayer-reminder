package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.Arrays;

/**
 * 30/60 秒客户端性能测试。只在测试期间采样，避免后台长期计时。
 */
final class PerformanceTest {
    private static final int SLOT_TICKS = 20;
    private static boolean running;
    private static long startNanos;
    private static int durationSeconds = 60;
    private static int lastDurationSeconds = 60;
    private static PerformanceSnapshot lastSnapshot;
    private static int tickCounter;
    private static int samples;
    private static final int[] PINGS = new int[60];
    private static final double[] BANDWIDTH = new double[60];
    private static final int[] UPLOAD = new int[60];

    private PerformanceTest() {
    }

    static boolean isRunning() {
        return running;
    }

    static int secondsLeft() {
        if (!running) return 0;
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000_000L;
        return Math.max(0, durationSeconds - (int) elapsed);
    }

    static void start(Minecraft client, int seconds) {
        if (client == null || client.player == null) {
            return;
        }
        running = true;
        durationSeconds = seconds;
        lastDurationSeconds = seconds;
        startNanos = System.nanoTime();
        tickCounter = 0;
        samples = 0;
        Arrays.fill(PINGS, 0);
        Arrays.fill(BANDWIDTH, 0);
        Arrays.fill(UPLOAD, 0);
        FpsHistory.beginTest();
        NetworkHistory.reset();
        openNetworkCharts(client);
        client.setScreenAndShow(null);
        SafetyFakeplayerReminder.sendChat(client, Component.literal(
                "开始（" + seconds + "）s测试，完成测试将在聊天栏汇报")
                .withStyle(ChatFormatting.AQUA));
    }

    static void tick(Minecraft client) {
        if (!running || client == null || client.player == null) {
            return;
        }
        if (++tickCounter < SLOT_TICKS) {
            return;
        }
        tickCounter = 0;
        if (samples < 60) {
            PINGS[samples] = currentPing(client);
            BANDWIDTH[samples] = currentBandwidth(client);
            UPLOAD[samples] = Math.round(PerformanceSnapshot.sentPackets(client));
            samples++;
        }
        long elapsed = (System.nanoTime() - startNanos) / 1_000_000_000L;
        if (elapsed >= durationSeconds) {
            finish(client);
        }
    }

    static void abort() {
        running = false;
        FpsHistory.endTest();
    }

    static PerformanceSnapshot latestSnapshot() {
        return lastSnapshot;
    }

    static int lastDurationSeconds() {
        return lastDurationSeconds;
    }

    static void restart(Minecraft client) {
        start(client, lastDurationSeconds > 0 ? lastDurationSeconds : 60);
    }

    static void openLatest(Minecraft client) {
        if (lastSnapshot == null) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal("还没有性能测试结果，请先开始测试。")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        client.execute(() -> client.setScreenAndShow(new PerformanceScreen(lastSnapshot)));
    }

    private static void finish(Minecraft client) {
        running = false;
        FpsHistory.endTest();
        int n = samples;
        if (n <= 0) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "性能测试没有采到数据，请确认已经进入世界。").withStyle(ChatFormatting.RED));
            return;
        }
        int[] pings = Arrays.copyOf(PINGS, n);
        double[] bandwidth = Arrays.copyOf(BANDWIDTH, n);
        int[] upload = Arrays.copyOf(UPLOAD, n);
        int pmin = Arrays.stream(pings).min().orElse(0);
        int pmax = Arrays.stream(pings).max().orElse(0);
        int pavg = (int) Math.round(Arrays.stream(pings).average().orElse(0));
        double bmin = Arrays.stream(bandwidth).min().orElse(0);
        double bmax = Arrays.stream(bandwidth).max().orElse(0);
        double bavg = Arrays.stream(bandwidth).average().orElse(0);
        NetworkStats network = new NetworkStats(pings[n - 1], pmin, pavg, pmax,
                bandwidth[n - 1], bmin, bavg, bmax, 0.5, pings, bandwidth, upload);
        PerformanceSnapshot snapshot = PerformanceSnapshot.collect(client).withTest(network, FpsHistory.average(client));
        lastSnapshot = snapshot;
        MutableComponent report = Component.literal("[报告]")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer report"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("打开测试结果图"))));
        SafetyFakeplayerReminder.sendChat(client, Component.literal("已完成测试，点击")
                .append(report).append("获取"));
    }

    private static void openNetworkCharts(Minecraft client) {
        try {
            DebugScreenOverlay overlay = client.getDebugOverlay();
            if (!overlay.showNetworkCharts()) {
                overlay.toggleNetworkCharts();
            }
        } catch (Throwable ignored) {
        }
    }

    private static int currentPing(Minecraft client) {
        try {
            PlayerInfo info = client.getConnection() == null || client.player == null
                    ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
            if (info != null) {
                return Math.max(0, info.getLatency());
            }
        } catch (Throwable ignored) {
        }
        try {
            var logger = client.getDebugOverlay().getPingLogger();
            if (logger.size() > 0) {
                return (int) logger.get(logger.size() - 1);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static double currentBandwidth(Minecraft client) {
        try {
            var logger = client.getDebugOverlay().getBandwidthLogger();
            if (logger.size() > 0) {
                return Math.max(0, logger.get(logger.size() - 1) * 20.0);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
