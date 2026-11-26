package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 读取 Carpet 的 {@code /log tps} HUD。
 *
 * <p>Carpet 会把 TPS/MSPT 写进 tab 列表页脚，客户端通过
 * {@code PlayerTabOverlayMixin} 截获页脚文本。{@code /log tps}
 * 是 Carpet 的 HUD logger；Servux 本身没有同名指令。</p>
 */
public final class TpsMonitor {
    private static final Pattern TPS_LINE = Pattern.compile(
            "TPS:\\s*([0-9]+(?:\\.[0-9]+)?).*?MSPT:\\s*([0-9]+(?:\\.[0-9]+)?)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    /** Carpet TIS Addition 的 /log entityIdCounter HUD 行。 */
    private static final Pattern EID_LINE = Pattern.compile(
            "EID\\s+(\\d+)\\s+([0-9]+(?:\\.[0-9]+)?)%\\s+(\\d+(?:\\.\\d+)?/s|-)",
            Pattern.CASE_INSENSITIVE);
    /** Carpet 的 /log mobcaps 在 tab 页脚里是 8 组 “当前/上限”，顺序与 MobCategory 一致。 */
    private static final Pattern MOBCAPS_PART = Pattern.compile("(-?\\d+|-)\\s*/\\s*(-?\\d+)");
    private static final int MOBCAPS_CATEGORIES = 8;
    private static final long FRESH_MILLIS = 30_000L;
    private static final long WAIT_MILLIS = 4_000L;
    private static final long MOBCAPS_FRESH_MILLIS = 5_000L;

    private static double lastTps;
    private static double lastMspt;
    private static long lastUpdate;
    private static long pendingSince;
    private static boolean subscriptionSent;

    private static long lastEid;
    private static double lastEidPercent;
    private static double lastEidSpeed = Double.NaN;
    private static long lastEidUpdate;
    private static long eidRequestedAt;

    private static final int[] mobcapsCurrent = new int[MOBCAPS_CATEGORIES];
    private static final int[] mobcapsCap = new int[MOBCAPS_CATEGORIES];
    private static volatile boolean mobcapsValid;
    private static volatile long lastMobcapsUpdate;
    private static long mobcapsRequestedAt;

    private TpsMonitor() {
    }

    static void reset() {
        lastTps = 0.0D;
        lastMspt = 0.0D;
        lastUpdate = 0L;
        pendingSince = 0L;
        subscriptionSent = false;
        lastEid = 0L;
        lastEidPercent = 0.0D;
        lastEidSpeed = Double.NaN;
        lastEidUpdate = 0L;
        eidRequestedAt = 0L;
        java.util.Arrays.fill(mobcapsCurrent, 0);
        java.util.Arrays.fill(mobcapsCap, 0);
        mobcapsValid = false;
        lastMobcapsUpdate = 0L;
        mobcapsRequestedAt = 0L;
    }

    static boolean hasFreshData() {
        return lastUpdate > 0L && System.currentTimeMillis() - lastUpdate <= FRESH_MILLIS;
    }

    static double getTps() {
        return lastTps;
    }

    static double getMspt() {
        return lastMspt;
    }

    static boolean hasFreshEidData() {
        return lastEidUpdate > 0L && System.currentTimeMillis() - lastEidUpdate <= FRESH_MILLIS;
    }

    static long getEid() {
        return lastEid;
    }

    static double getEidPercent() {
        return lastEidPercent;
    }

    /** 每秒实体 ID 增量；HUD 显示 “-” 时为 NaN。 */
    static double getEidSpeed() {
        return lastEidSpeed;
    }

    static boolean hasFreshMobcaps() {
        return mobcapsValid
                && lastMobcapsUpdate > 0L
                && System.currentTimeMillis() - lastMobcapsUpdate <= MOBCAPS_FRESH_MILLIS;
    }

    /** Carpet 页脚里的 8 类 mobcap 快照；没有数据时返回 null。 */
    static MobCaps getMobcaps() {
        if (!hasFreshMobcaps()) {
            return null;
        }
        return new MobCaps(mobcapsCurrent.clone(), mobcapsCap.clone());
    }

    /**
     * 请求 Carpet 的 /log mobcaps HUD。它和 /log tps 一样输出到 tab 页脚，
     * 不是聊天栏；如果玩家已经开着这个 logger，页脚里会直接有数据。
     */
    static void requestMobcaps(Minecraft client) {
        if (client == null || client.player == null || client.player.connection == null
                || hasFreshMobcaps()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - mobcapsRequestedAt < 10_000L) {
            return;
        }
        mobcapsRequestedAt = now;
        client.player.connection.sendCommand("log mobcaps");
    }

    /**
     * 请求 Carpet TIS Addition 的 entityIdCounter HUD。
     *
     * <p>该 logger 只存在于 TIS Addition，不是原版 Carpet；没有安装时
     * 服务端会返回未知指令，本模组只把数据标为“暂未获取”。</p>
     */
    static void requestEntityIdCounter(Minecraft client) {
        if (client == null || client.player == null || client.player.connection == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - eidRequestedAt < 10_000L) {
            return;
        }
        eidRequestedAt = now;
        client.player.connection.sendCommand("log entityIdCounter");
    }

    /** worldtest 时顺带请求一次 Carpet 的 /log tps，不阻塞报告。 */
    static void requestRefresh(Minecraft client) {
        if (client == null || client.player == null || client.player.connection == null || hasFreshData()) {
            return;
        }
        client.player.connection.sendCommand("log tps");
    }

    /**
     * Carpet 的 /log mobcaps 除了 HUD 页脚，还会把同一条紧凑统计发到系统聊天。
     * 只依赖页脚会在部分客户端/服务端组合下漏掉，所以聊天侧也解析一次。
     */
    public static void acceptChat(Component message) {
        if (message != null) {
            parseMobcaps(message.getString());
        }
    }

    /** 由 Mixin 在 tab 页脚更新时调用。 */
    public static void acceptFooter(Component footer) {
        if (footer == null) {
            return;
        }
        parseMobcaps(footer.getString());

        Matcher eidMatcher = EID_LINE.matcher(footer.getString());
        if (eidMatcher.find()) {
            try {
                lastEid = Long.parseLong(eidMatcher.group(1));
                lastEidPercent = Double.parseDouble(eidMatcher.group(2));
                String speedText = eidMatcher.group(3);
                lastEidSpeed = "-".equals(speedText)
                        ? Double.NaN
                        : Double.parseDouble(speedText.substring(0, speedText.length() - 2));
                lastEidUpdate = System.currentTimeMillis();
            } catch (NumberFormatException ignored) {
                // 单行解析失败不影响 TPS 数据。
            }
        }

        Matcher matcher = TPS_LINE.matcher(footer.getString());
        if (!matcher.find()) {
            return;
        }
        try {
            lastTps = Double.parseDouble(matcher.group(1));
            lastMspt = Double.parseDouble(matcher.group(2));
            lastUpdate = System.currentTimeMillis();
        } catch (NumberFormatException ignored) {
            return;
        }

        if (pendingSince > 0L) {
            pendingSince = 0L;
            announce(Minecraft.getInstance(), lastTps, lastMspt, true);
        }
    }

    /**
     * Carpet 的 mobcaps HUD 是一行紧凑格式：
     * {@code 80/70,10/10,0/10,...}，没有类别名，必须按 8 个类别顺序解析。
     */
    private static void parseMobcaps(String footerText) {
        for (String rawLine : footerText.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || !line.contains("/")) {
                continue;
            }
            int[] current = new int[MOBCAPS_CATEGORIES];
            int[] cap = new int[MOBCAPS_CATEGORIES];
            Matcher matcher = MOBCAPS_PART.matcher(line);
            int count = 0;
            while (matcher.find() && count < MOBCAPS_CATEGORIES) {
                String currentText = matcher.group(1);
                current[count] = "-".equals(currentText) ? -1 : Integer.parseInt(currentText);
                cap[count] = Integer.parseInt(matcher.group(2));
                count++;
            }
            if (count < MOBCAPS_CATEGORIES) {
                continue;
            }
            System.arraycopy(current, 0, mobcapsCurrent, 0, MOBCAPS_CATEGORIES);
            System.arraycopy(cap, 0, mobcapsCap, 0, MOBCAPS_CATEGORIES);
            mobcapsValid = true;
            lastMobcapsUpdate = System.currentTimeMillis();
            return;
        }
    }

    /** 页脚 mobcap 快照；数组顺序为 MONSTER, CREATURE, ...，共 8 项。 */
    record MobCaps(int[] current, int[] cap) {
    }

    /** 召唤假人后调用；有新鲜数据就直接检查，否则订阅一次 /log tps。 */
    static void checkOnSpawn(Minecraft client) {
        if (client == null || client.player == null || SafetyFakeplayerReminder.CONFIG == null
                || !SafetyFakeplayerReminder.CONFIG.tpsCheck) {
            return;
        }

        long now = System.currentTimeMillis();
        if (lastUpdate > 0L && now - lastUpdate <= FRESH_MILLIS) {
            announce(client, lastTps, lastMspt, false);
            return;
        }

        pendingSince = now;
        if (!subscriptionSent) {
            subscriptionSent = true;
            // 只订阅一次；如果玩家本来就开着 /log tps，页脚里已经有数据，
            // 上面 lastUpdate 的判断会直接走检查分支，不会把它误关掉。
            client.player.connection.sendCommand("log tps");
        }
    }

    /** 每 tick 检查是否等太久；失败时明确告诉玩家没有拿到数据。 */
    static void tick(Minecraft client) {
        if (pendingSince <= 0L || client == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - pendingSince < WAIT_MILLIS) {
            return;
        }
        pendingSince = 0L;
        // 允许下一次召唤重新尝试 /log tps；否则一次超时后本次会话再也不会订阅。
        subscriptionSent = false;
        SafetyFakeplayerReminder.sendReminder(client,
                Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                        .append(Component.literal("未能获取服务器 TPS/MSPT（已尝试 /log tps）。"
                                        + "请确认服务器安装了 Carpet，且当前账号有 /log 权限。")
                                .withStyle(ChatFormatting.RED)));
    }

    private static void announce(Minecraft client, double tps, double mspt, boolean verbose) {
        if (client == null || SafetyFakeplayerReminder.CONFIG == null) {
            return;
        }
        double tpsThreshold = SafetyFakeplayerReminder.CONFIG.tpsThreshold;
        double msptThreshold = SafetyFakeplayerReminder.CONFIG.msptThreshold;
        boolean lowTps = tps < tpsThreshold;
        boolean highMspt = mspt > msptThreshold;

        if (lowTps || highMspt) {
            StringBuilder detail = new StringBuilder();
            if (lowTps) {
                detail.append("TPS ").append(format(tps)).append("（低于 ").append(format(tpsThreshold)).append("）");
            }
            if (highMspt) {
                if (!detail.isEmpty()) {
                    detail.append("，");
                }
                detail.append("MSPT ").append(format(mspt)).append("（高于 ").append(format(msptThreshold)).append("）");
            }
            SafetyFakeplayerReminder.sendReminder(client,
                    Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                            .append(Component.literal("服务器性能告警：" + detail + "。请谨慎召唤假人。")
                                    .withStyle(ChatFormatting.RED)));
        } else if (verbose) {
            SafetyFakeplayerReminder.sendReminder(client,
                    Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                            .append(Component.literal("服务器性能正常：TPS " + format(tps)
                                            + "，MSPT " + format(mspt) + "。")
                                    .withStyle(ChatFormatting.GREEN)));
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
