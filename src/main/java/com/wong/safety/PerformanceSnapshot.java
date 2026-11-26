package com.wong.safety;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** F3+3 网络图表的采样快照。 */
record NetworkStats(
        int pingLast, int pingMin, int pingAvg, int pingMax,
        double bandwidthLast, double bandwidthMin, double bandwidthAvg, double bandwidthMax,
        double downRatio, int[] pingHistory, double[] bandwidthHistory, int[] uploadHistory
) {
    static NetworkStats empty(int ping, float packetsOut, float packetsIn) {
        double ratio = packetsIn + packetsOut <= 0 ? 0.5 : packetsIn / (double) (packetsIn + packetsOut);
        return new NetworkStats(ping, ping, ping, ping, 0, 0, 0, 0, ratio,
                new int[0], new double[0], new int[0]);
    }

    static NetworkStats collect(Minecraft client, float packetsOut, float packetsIn, int fallbackPing) {
        int[] pings = new int[60];
        double[] bandwidth = new double[60];
        int pn = 0;
        int bn = 0;
        int pmin = Integer.MAX_VALUE;
        int pmax = 0;
        long psum = 0;
        double bmin = Double.MAX_VALUE;
        double bmax = 0;
        double bsum = 0;
        try {
            DebugScreenOverlay overlay = client.getDebugOverlay();
            var pingLogger = overlay.getPingLogger();
            int pstart = Math.max(0, pingLogger.size() - pings.length);
            for (int i = pstart; i < pingLogger.size() && pn < pings.length; i++) {
                int v = (int) pingLogger.get(i);
                if (v < 0) continue;
                pings[pn++] = v;
                pmin = Math.min(pmin, v);
                pmax = Math.max(pmax, v);
                psum += v;
            }
            var bandwidthLogger = overlay.getBandwidthLogger();
            int bstart = Math.max(0, bandwidthLogger.size() - bandwidth.length);
            for (int i = bstart; i < bandwidthLogger.size() && bn < bandwidth.length; i++) {
                double v = Math.max(0, bandwidthLogger.get(i) * 20.0);
                bandwidth[bn++] = v;
                bmin = Math.min(bmin, v);
                bmax = Math.max(bmax, v);
                bsum += v;
            }
        } catch (Throwable ignored) {
        }
        int pingLast = pn > 0 ? pings[pn - 1] : fallbackPing;
        int pavg;
        if (pn == 0) {
            pmin = Math.max(0, fallbackPing);
            pmax = pmin;
            pavg = pmin;
        } else {
            pavg = (int) Math.round(psum / (double) pn);
        }
        if (bn == 0) {
            bmin = 0;
            bmax = 0;
        }
        double ratio = packetsIn + packetsOut <= 0 ? 0.5 : packetsIn / (double) (packetsIn + packetsOut);
        int[] upload = NetworkHistory.snapshot();
        return new NetworkStats(pingLast, pmin, pavg, pmax,
                bn > 0 ? bandwidth[bn - 1] : 0, bmin, bn > 0 ? bsum / bn : 0, bmax, ratio,
                Arrays.copyOf(pings, pn), Arrays.copyOf(bandwidth, bn), upload);
    }
}

/** 客户端性能快照；不依赖 F3 打开，直接读运行时、硬件和游戏数据。 */
record PerformanceSnapshot(
        String os,
        String arch,
        String javaVersion,
        String javaVendor,
        String cpuModel,
        String gpuModel,
        int cores,
        long systemMemoryMb,
        long maxMemoryMb,
        long usedMemoryMb,
        int fps,
        int renderDistance,
        int simulationDistance,
        String graphics,
        int windowWidth,
        int windowHeight,
        int entities,
        int chunks,
        String dimension,
        String position,
        int ping,
        String server,
        String player,
        String uuid,
        String skinHash,
        float packetsOut,
        float packetsIn,
        NetworkStats network
) {
    static void prewarmHardware() {
        HardwareProbe.prewarm();
    }

    static PerformanceSnapshot collect(Minecraft client) {
        Runtime runtime = Runtime.getRuntime();
        long maxMb = runtime.maxMemory() / (1024L * 1024L);
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        String server = "本地 / 未连接";
        try {
            if (client.getConnection() != null && client.getConnection().getServerData() != null) {
                String ip = client.getConnection().getServerData().ip;
                server = ip == null || ip.isBlank() ? server : ip;
            }
        } catch (RuntimeException ignored) {
        }
        String player = client.player == null ? "-" : client.player.getGameProfile().name();
        String uuid = client.player == null ? "-" : client.player.getUUID().toString();
        String graphics = "-";
        try {
            graphics = String.valueOf(client.options.graphicsPreset().get());
        } catch (RuntimeException ignored) {
        }

        String dimension = "-";
        String position = "-";
        int chunks = 0;
        if (client.level != null) {
            dimension = client.level.dimension().identifier().toString();
            chunks = client.level.getChunkSource().getLoadedChunksCount();
            if (client.player != null) {
                position = String.format(Locale.ROOT, "%.1f, %.1f, %.1f",
                        client.player.getX(), client.player.getY(), client.player.getZ());
            }
        }

        int ping = -1;
        try {
            PlayerInfo info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
            if (info != null) {
                ping = info.getLatency();
            }
        } catch (RuntimeException ignored) {
        }

        String[] hardware = HardwareProbe.cached();
        float[] packets = packetStats(client);
        NetworkStats network = NetworkStats.collect(client, packets[0], packets[1], ping);
        ping = network.pingAvg();
        return new PerformanceSnapshot(
                System.getProperty("os.name", "?") + " " + System.getProperty("os.version", ""),
                System.getProperty("os.arch", "?"),
                System.getProperty("java.version", "?"),
                System.getProperty("java.vendor", "?"),
                hardware[0], hardware[1],
                runtime.availableProcessors(), readSystemMemoryMb(), maxMb, usedMb,
                FpsHistory.average(client), value(client, true), value(client, false), graphics,
                client.getWindow().getWidth(), client.getWindow().getHeight(),
                client.level == null ? 0 : client.level.getEntityCount(), chunks,
                dimension, position, ping, server, player, uuid, skinHash(client), packets[0], packets[1], network);
    }

    static float sentPackets(Minecraft client) {
        return packetStats(client)[0];
    }

    private static float[] packetStats(Minecraft client) {
        try {
            Object listener = client.getConnection();
            if (listener == null) {
                return new float[]{0f, 0f};
            }
            var field = listener.getClass().getSuperclass().getDeclaredField("connection");
            field.setAccessible(true);
            Object connection = field.get(listener);
            if (connection instanceof net.minecraft.network.Connection c) {
                return new float[]{c.getAverageSentPackets(), c.getAverageReceivedPackets()};
            }
        } catch (Throwable ignored) {
        }
        return new float[]{0f, 0f};
    }

    private static int value(Minecraft client, boolean render) {
        try {
            return render ? client.options.renderDistance().get() : client.options.simulationDistance().get();
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    private static long readSystemMemoryMb() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean os) {
                return os.getTotalMemorySize() / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    static String skinHash(Minecraft client) {
        try {
            if (client.player != null && client.getConnection() != null) {
                PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
                if (info != null) {
                    PlayerSkin skin = info.getSkin();
                    String path = skin.body().texturePath().getPath();
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    if (name.length() > 2 && !name.equals("steve") && !name.equals("alex")
                            && !name.equals("steve.png") && !name.equals("alex.png")) {
                        return name;
                    }
                    String fromInfo = textureHash(info.getProfile());
                    if (!fromInfo.isEmpty()) {
                        return fromInfo;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return textureHash(client.getGameProfile());
    }

    private static String textureHash(GameProfile profile) {
        try {
            var textures = profile == null ? null : profile.properties().get("textures");
            if (textures == null || textures.isEmpty()) {
                return "";
            }
            String json = new String(Base64.getDecoder().decode(textures.iterator().next().value()),
                    StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonObject skin = root.getAsJsonObject("textures").getAsJsonObject("SKIN");
            String url = skin.get("url").getAsString();
            return url.substring(url.lastIndexOf('/') + 1);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String sha1Utf16Le(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                digest.update((byte) (c & 0xFF));
                digest.update((byte) ((c >> 8) & 0xFF));
            }
            byte[] bytes = digest.digest();
            StringBuilder out = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                out.append(Character.forDigit((b >> 4) & 0xF, 16));
                out.append(Character.forDigit(b & 0xF, 16));
            }
            return out.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    PerformanceSnapshot withTest(NetworkStats testNetwork, int testFps) {
        return new PerformanceSnapshot(os, arch, javaVersion, javaVendor, cpuModel, gpuModel, cores,
                systemMemoryMb, maxMemoryMb, usedMemoryMb, testFps, renderDistance, simulationDistance,
                graphics, windowWidth, windowHeight, entities, chunks, dimension, position,
                testNetwork.pingAvg(), server, player, uuid, skinHash, packetsOut, packetsIn, testNetwork);
    }

    PerformanceSnapshot maskedView() {
        return new PerformanceSnapshot(os, arch, javaVersion, javaVendor, cpuModel, gpuModel, cores,
                systemMemoryMb, maxMemoryMb, usedMemoryMb, fps, renderDistance, simulationDistance,
                graphics, windowWidth, windowHeight, entities, chunks, dimension, position, ping,
                maskedServer(), player, maskedUuid(), skinHash, packetsOut, packetsIn, network);
    }

    String maskedServer() {
        return maskServer(server);
    }

    String maskedUuid() {
        return uuid == null || uuid.length() < 12 ? "****" : "****" + uuid.substring(uuid.length() - 8);
    }

    static String maskServer(String value) {
        if (value == null || value.isBlank()) {
            return "****";
        }
        int colon = value.lastIndexOf(':');
        String host = colon > 0 ? value.substring(0, colon) : value;
        if (host.length() <= 4) {
            return "****";
        }
        return host.charAt(0) + "***" + host.charAt(host.length() - 1)
                + (colon > 0 ? value.substring(colon) : "");
    }

    enum Tier { LOW, MID, HIGH, EXTREME }

    Tier tier() {
        String gpu = lower(gpuModel);
        String cpu = lower(cpuModel);
        boolean flagshipGpu = containsAny(gpu, "rtx 4090", "rtx 5090", "rtx 4080", "rtx 5080",
                "rtx 4070 ti", "rx 7900", "rx 9070", "arc a770");
        boolean weakGpu = containsAny(gpu, "gtx 10", "gtx 16", "rx 5", "rx 6", "intel uhd",
                "iris", "vega", "mx150", "mx250", "uhd graphics");
        boolean flagshipCpu = containsAny(cpu, "ryzen 9", "i9", "threadripper", "ultra 9", "xeon");
        boolean weakCpu = containsAny(cpu, "ryzen 3", "i3", "celeron", "pentium", "atom", "n5105", "n100");
        if (flagshipGpu || flagshipCpu || fps > 500) {
            return Tier.EXTREME;
        }
        if (flagshipGpu || (fps >= 90 && maxMemoryMb >= 8192)) {
            return Tier.HIGH;
        }
        if (weakGpu || weakCpu || fps < 50 || maxMemoryMb <= 2048) {
            return Tier.LOW;
        }
        return Tier.MID;
    }

    String johnny() {
        return switch (tier()) {
            case LOW -> "牛逼啊V，路边捡的黑超梦都敢看。";
            case MID -> "别急着冲，V。夜之城可没有活着的传奇";
            case HIGH -> "不错的义体，V。至少这次不用拿命赌";
            case EXTREME -> "该死的公司狗产品，V。";
        };
    }

    String comment() {
        return switch (tier()) {
            case LOW -> "性能偏紧：建议降低渲染距离、关闭光影和粒子，并给游戏分配更多内存。";
            case MID -> "配置中等：日常游玩够用，建议把渲染距离控制在 12–16，避免同时开启高画质光影。";
            case HIGH -> "高性能配置：当前负载较轻，可以保持较大渲染距离和高画质。";
            case EXTREME -> "旗舰配置：硬件余量充足，当前负载远低于上限，适合高画质和高渲染距离。";
        };
    }

    String modernComment() {
        return "现代文 // V：" + comment();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    String encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
                 DataOutputStream out = new DataOutputStream(gzip)) {
                out.writeByte(2);
                out.writeUTF(safe(os, 64));
                out.writeUTF(safe(arch, 16));
                out.writeUTF(safe(javaVersion, 24));
                out.writeUTF(safe(javaVendor, 32));
                out.writeUTF(safe(cpuModel, 96));
                out.writeUTF(safe(gpuModel, 96));
                out.writeInt(cores);
                out.writeLong(systemMemoryMb);
                out.writeLong(maxMemoryMb);
                out.writeLong(usedMemoryMb);
                out.writeInt(fps);
                out.writeInt(renderDistance);
                out.writeInt(simulationDistance);
                out.writeUTF(safe(graphics, 32));
                out.writeInt(windowWidth);
                out.writeInt(windowHeight);
                out.writeInt(entities);
                out.writeInt(chunks);
                out.writeUTF(safe(dimension, 80));
                out.writeUTF(safe(position, 64));
                out.writeInt(ping);
                out.writeUTF(safe(server, 96));
                out.writeUTF(safe(player, 32));
                out.writeUTF(safe(uuid, 48));
                out.writeUTF(safe(skinHash, 48));
            }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch (IOException ex) {
            return "";
        }
    }

    static PerformanceSnapshot decode(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            byte[] raw = Base64.getUrlDecoder().decode(payload);
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(raw)))) {
                int version = in.readByte();
                if (version == 1) {
                    return new PerformanceSnapshot(
                            safe(in.readUTF(), 64), safe(in.readUTF(), 16), safe(in.readUTF(), 24), "?",
                            "未采集", "未采集", in.readInt(), -1, in.readLong(), in.readLong(),
                            in.readInt(), in.readInt(), in.readInt(), safe(in.readUTF(), 32),
                            in.readInt(), in.readInt(), in.readInt(), 0, "-", "-", -1,
                            safe(in.readUTF(), 96), safe(in.readUTF(), 32), safe(in.readUTF(), 48), "", 0f, 0f,
                            NetworkStats.empty(-1, 0f, 0f));
                }
                if (version != 2) {
                    return null;
                }
                return new PerformanceSnapshot(
                        safe(in.readUTF(), 64), safe(in.readUTF(), 16), safe(in.readUTF(), 24),
                        safe(in.readUTF(), 32), safe(in.readUTF(), 96), safe(in.readUTF(), 96),
                        in.readInt(), in.readLong(), in.readLong(), in.readLong(),
                        in.readInt(), in.readInt(), in.readInt(), safe(in.readUTF(), 32),
                        in.readInt(), in.readInt(), in.readInt(), in.readInt(),
                        safe(in.readUTF(), 80), safe(in.readUTF(), 64), in.readInt(),
                        safe(in.readUTF(), 96), safe(in.readUTF(), 32), safe(in.readUTF(), 48),
                        safe(in.readUTF(), 48), 0f, 0f, NetworkStats.empty(-1, 0f, 0f));
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static String safe(String value, int max) {
        String text = value == null ? "" : value.replace("[", "").replace("]", "").trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    String osLine() {
        return os + " / " + arch;
    }

    String memoryLine() {
        return usedMemoryMb + " / " + maxMemoryMb + " MB";
    }

    String systemMemoryLine() {
        return systemMemoryMb < 0 ? "未知" : systemMemoryMb + " MB";
    }

    String serverLine(boolean masked) {
        return masked ? maskedServer() : server;
    }

    String uuidLine(boolean masked) {
        return masked ? maskedUuid() : uuid;
    }

    String pingLine() {
        return ping < 0 ? "-" : ping + " ms";
    }

    String packetLine() {
        return Math.round(packetsOut) + " ↑ / " + Math.round(packetsIn) + " ↓";
    }

    String packetOutLine() {
        return Math.round(packetsOut) + " pkt/s";
    }

    String packetInLine() {
        return Math.round(packetsIn) + " pkt/s";
    }

    String gpuHint() {
        String name = os.toLowerCase(Locale.ROOT);
        return name.contains("windows") ? "Windows 客户端" : "客户端";
    }

    /** Windows 下用系统命令取 CPU/GPU 名称；失败时退化为环境变量。 */
    private static final class HardwareProbe {
        private static volatile String[] CACHE;
        private static volatile boolean PROBING;

        static void prewarm() {
            if (PROBING) {
                return;
            }
            PROBING = true;
            Thread thread = new Thread(HardwareProbe::read, "STAHelp hardware probe");
            thread.setDaemon(true);
            thread.start();
        }

        static String[] cached() {
            String[] value = CACHE;
            if (value == null || fallbackCpu(value[0]) || "未知 GPU".equals(value[1])) {
                prewarm();
            }
            String cpu = value == null || fallbackCpu(value[0])
                    ? System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "未知 CPU") : value[0];
            String gpu = value == null || "未知 GPU".equals(value[1]) ? glRenderer() : value[1];
            return new String[]{cpu, gpu};
        }

        private static boolean fallbackCpu(String cpu) {
            return cpu == null || cpu.isBlank() || cpu.startsWith("AMD64 Family")
                    || cpu.startsWith("Intel64 Family") || cpu.startsWith("x86 Family")
                    || cpu.startsWith("未知");
        }

        static String[] read() {
            String cpu = System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "未知 CPU");
            String gpu = "未知 GPU";
            if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows")) {
                // Fast path: registry lookup is much quicker than a cold PowerShell process.
                try {
                    Process process = new ProcessBuilder("reg", "query",
                            "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0",
                            "/v", "ProcessorNameString").redirectErrorStream(true).start();
                    if (process.waitFor(1200, TimeUnit.MILLISECONDS)) {
                        String line = process.inputReader(StandardCharsets.UTF_8).lines()
                                .filter(l -> l.contains("REG_SZ")).findFirst().orElse("");
                        int idx = line.indexOf("REG_SZ");
                        if (idx >= 0 && line.length() > idx + 6) {
                            cpu = line.substring(idx + 6).trim();
                        }
                    } else {
                        process.destroyForcibly();
                    }
                } catch (Exception ignored) {
                }
                if (fallbackCpu(cpu)) {
                    try {
                        Process process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                                "-WindowStyle", "Hidden", "-Command",
                                "$c=(Get-CimInstance Win32_Processor | Select-Object -First 1 -ExpandProperty Name);"
                                        + "$g=(Get-CimInstance Win32_VideoController | Select-Object -First 1 -ExpandProperty Name);"
                                        + "Write-Output $c;Write-Output $g")
                                .redirectErrorStream(true).start();
                        if (!process.waitFor(5000, TimeUnit.MILLISECONDS)) {
                            process.destroyForcibly();
                        } else {
                            List<String> lines = process.inputReader(StandardCharsets.UTF_8).lines().toList();
                            if (!lines.isEmpty() && !lines.get(0).isBlank()) {
                                cpu = lines.get(0).trim();
                            }
                            if (lines.size() > 1 && !lines.get(1).isBlank()) {
                                gpu = lines.get(1).trim();
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            CACHE = new String[]{cpu, gpu};
            PROBING = false;
            return CACHE;
        }

        private static String glRenderer() {
            try {
                String value = org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER);
                return value == null || value.isBlank() ? "未知 GPU" : value.replace("/PCIe/SSE2", "");
            } catch (Throwable ignored) {
                return "未知 GPU";
            }
        }
    }
}
