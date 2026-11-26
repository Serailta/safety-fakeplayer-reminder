package com.wong.safety;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 通过 Servux 的 hud_metadata 通道读取服务器 TPS / mobcap 数据，
 * 并在本地生成 /staFakeplayer worldtest 报告。
 *
 * <p>如果安装了 MiniHUD，则复用它已经建立的 Servux 会话：MiniHUD
 * 是 hud_metadata 通道的持有者，我们再注册一个同通道接收器会被
 * Fabric 的 putIfAbsent 忽略，因此直接读取 MiniHUD 已解析的数据，
 * 并通过 MiniHUD 的 handler 发送一次 logger 请求。没有 MiniHUD 时
 * 才使用本模组自己的最小 Servux 协议实现。</p>
 */
final class ServuxWorldtest {
    private static final Identifier CHANNEL = Identifier.fromNamespaceAndPath("servux", "hud_metadata");
    private static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(CHANNEL);

    private static final int S2C_METADATA = 1;
    private static final int C2S_METADATA_REQUEST = 2;
    private static final int S2C_DATA_LOGGER_TICK = 7;
    private static final int C2S_DATA_LOGGER_REQUEST = 8;
    private static final int C2S_UNREGISTER = 9;

    private static final long TIMEOUT_MS = 5000L;

    private static boolean registered;
    private static boolean pending;
    private static long requestedAt;
    private static boolean metadataReceived;

    /** Servux 先回了 TPS、mob_caps 稍晚到时，给 Carpet 页脚一个补充窗口。 */
    private static boolean waitingForMobcaps;
    private static long waitingUntil;
    private static double waitingTps;
    private static double waitingMspt;
    private static boolean waitingHasTps;

    /** MiniHUD 已经持有 servux:hud_metadata；此时不再注册我们自己的 codec。 */
    private static boolean miniHudMode;

    private ServuxWorldtest() {
    }

    static void register() {
        if (registered) {
            return;
        }
        registered = true;

        if (miniHudInstalled()) {
            miniHudMode = true;
            return;
        }

        PayloadTypeRegistry.serverboundPlay().register(TYPE, Payload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TYPE, Payload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) ->
                context.client().execute(() -> handle(payload)));
    }

    private static boolean miniHudInstalled() {
        try {
            Class.forName("fi.dy.masa.minihud.network.ServuxHudPacket$Payload");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    static void reset() {
        pending = false;
        requestedAt = 0L;
        metadataReceived = false;
        waitingForMobcaps = false;
        waitingUntil = 0L;
    }

    static void tick(Minecraft client) {
        if (waitingForMobcaps) {
            if (TpsMonitor.hasFreshMobcaps() || System.currentTimeMillis() >= waitingUntil) {
                waitingForMobcaps = false;
                MobStats fallback = statsFromCarpet();
                report(client, waitingTps, waitingMspt, waitingHasTps, fallback);
            }
            return;
        }
        if (!pending || requestedAt <= 0L) {
            return;
        }
        if (miniHudMode) {
            pollMiniHud(client);
            return;
        }
        if (System.currentTimeMillis() - requestedAt > TIMEOUT_MS) {
            pending = false;
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[worldtest] 5 秒内没有收到 Servux 数据。请确认服务器安装了 Servux、"
                                    + "你在服务器有权限，并且没有其它模组占用 servux:hud_metadata。")
                            .withStyle(ChatFormatting.RED));
        }
    }

    static void request(Minecraft client) {
        if (client == null || client.getConnection() == null) {
            return;
        }
        register();

        // Carpet 的 TPS 页脚和 Servux 的日志是两条独立数据源，顺便刷新 Carpet。
        TpsMonitor.requestRefresh(client);
        TpsMonitor.requestEntityIdCounter(client);
        TpsMonitor.requestMobcaps(client);

        if (pending || waitingForMobcaps) {
            // 连续问号会重复触发；等待期间不再重复刷“请稍候”提示。
            return;
        }

        if (miniHudMode) {
            requestViaMiniHud(client);
            return;
        }

        if (!ClientPlayNetworking.canSend(TYPE)) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[worldtest] 当前服务器没有可用的 Servux hud_metadata 通道。")
                            .withStyle(ChatFormatting.RED));
            return;
        }

        pending = true;
        metadataReceived = false;
        requestedAt = System.currentTimeMillis();

        CompoundTag meta = new CompoundTag();
        meta.putInt("version", 3);
        send(C2S_METADATA_REQUEST, meta);
    }

    private static void requestViaMiniHud(Minecraft client) {
        if (!miniHudHasServux()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[worldtest] MiniHUD 尚未连接到 Servux。请确认 MiniHUD 的 HUD 数据同步"
                                    + "（HUD_DATA_SYNC）已开启，且服务器安装了 Servux。")
                            .withStyle(ChatFormatting.RED));
            return;
        }

        try {
            sendMiniHudLoggerRequest();
        } catch (ReflectiveOperationException | RuntimeException e) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[worldtest] 无法通过 MiniHUD 请求 Servux 数据："
                                    + e.getClass().getSimpleName())
                            .withStyle(ChatFormatting.RED));
            return;
        }

        pending = true;
        metadataReceived = true;
        requestedAt = System.currentTimeMillis();
    }

    private static void pollMiniHud(Minecraft client) {
        MiniHudSnapshot snapshot = MiniHudSnapshot.read();
        long elapsed = System.currentTimeMillis() - requestedAt;

        if (snapshot != null && snapshot.hasAllData()) {
            pending = false;
            requestedAt = 0L;
            report(client, snapshot.tps(), snapshot.mspt(), snapshot.hasTps(), snapshot.stats());
            return;
        }

        if (elapsed > TIMEOUT_MS) {
            pending = false;
            requestedAt = 0L;
            if (snapshot != null && snapshot.hasAnyData()) {
                report(client, snapshot.tps(), snapshot.mspt(), snapshot.hasTps(), snapshot.stats());
            } else {
                SafetyFakeplayerReminder.sendChat(client,
                        Component.literal("[worldtest] 未能从 MiniHUD 读取 Servux 数据。请确认 MiniHUD 的"
                                        + " HUD 数据同步（HUD_DATA_SYNC）已开启，且服务器允许 Servux 日志。")
                                .withStyle(ChatFormatting.RED));
            }
        }
    }

    private static boolean miniHudHasServux() {
        try {
            Class<?> managerClass = Class.forName("fi.dy.masa.minihud.data.HudDataManager");
            Object manager = managerClass.getMethod("getInstance").invoke(null);
            return (boolean) managerClass.getMethod("hasServuxServer").invoke(manager);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * 通过 MiniHUD 的 ServuxHudHandler 发送 logger 请求。这样不会碰
     * MiniHUD 的接收器，也不会因为重复注册 codec 抛 ClassCastException。
     */
    private static void sendMiniHudLoggerRequest() throws ReflectiveOperationException {
        Class<?> compoundClass = Class.forName("fi.dy.masa.malilib.util.data.tag.CompoundData");
        Class<?> packetClass = Class.forName("fi.dy.masa.minihud.network.ServuxHudPacket");
        Class<?> handlerClass = Class.forName("fi.dy.masa.minihud.network.ServuxHudHandler");
        Class<?> payloadClass = Class.forName("fi.dy.masa.malilib.network.IClientPayloadData");
        Object handler = handlerClass.getMethod("getInstance").invoke(null);
        var encode = handlerClass.getMethod("encodeClientData", payloadClass);

        // MiniHUD 通常在加入服务器时已握手；这里再发一次元数据请求，
        // 避免 MiniHUD 尚未完成握手时 logger 请求被 Servux 忽略。
        Object meta = compoundClass.getConstructor().newInstance();
        compoundClass.getMethod("putInt", String.class, int.class).invoke(meta, "version", 3);
        Object metaPacket = packetClass.getMethod("MetadataRequest", compoundClass).invoke(null, meta);
        encode.invoke(handler, metaPacket);

        Object compound = compoundClass.getConstructor().newInstance();
        compoundClass.getMethod("putInt", String.class, int.class).invoke(compound, "version", 3);
        compoundClass.getMethod("putBoolean", String.class, boolean.class).invoke(compound, "tps", true);
        compoundClass.getMethod("putBoolean", String.class, boolean.class).invoke(compound, "mob_caps", true);
        Object packet = packetClass.getMethod("DataLoggerRequest", compoundClass)
                .invoke(null, compound);
        encode.invoke(handler, packet);
    }

    private static void handle(Payload payload) {
        handle(payload.kind(), payload.nbt());
    }

    private static void handle(int kind, CompoundTag nbt) {
        Minecraft client = Minecraft.getInstance();
        if (!pending) {
            return;
        }
        if (kind == S2C_METADATA) {
            int version = nbt.getIntOr("version", -1);
            if (version < 3) {
                pending = false;
                SafetyFakeplayerReminder.sendChat(client,
                        Component.literal("[worldtest] Servux 协议版本过低（需要 3，实际 " + version + "）。")
                                .withStyle(ChatFormatting.RED));
                return;
            }
            metadataReceived = true;
            CompoundTag loggers = new CompoundTag();
            loggers.putBoolean("tps", true);
            loggers.putBoolean("mob_caps", true);
            send(C2S_DATA_LOGGER_REQUEST, loggers);
            return;
        }

        if (kind != S2C_DATA_LOGGER_TICK) {
            return;
        }
        if (!metadataReceived) {
            return;
        }

        pending = false;
        requestedAt = 0L;

        CompoundTag tpsTag = nbt.getCompound("tps").orElse(null);
        CompoundTag mobTag = nbt.getCompound("mob_caps").orElse(null);

        if (tpsTag == null && mobTag == null) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[worldtest] Servux 已响应，但没有返回 tps / mob_caps 数据。"
                                    + "请让服主检查 Servux 的 loggers_enable_list 配置。")
                            .withStyle(ChatFormatting.RED));
        } else if (mobTag == null && !TpsMonitor.hasFreshMobcaps()) {
            // Servux 的 tps 先到、mob_caps 后到，或者服务器没有启用 mob_caps；
            // 等 Carpet 的 /log mobcaps 页脚补充一下，避免过早报“没有数据”。
            waitingTps = tpsTag == null ? Double.NaN : tpsTag.getDoubleOr("tps", Double.NaN);
            waitingMspt = tpsTag == null ? Double.NaN : tpsTag.getDoubleOr("mspt", Double.NaN);
            waitingHasTps = !Double.isNaN(waitingTps);
            waitingForMobcaps = true;
            waitingUntil = System.currentTimeMillis() + 1500L;
        } else {
            report(client, tpsTag, mobTag);
        }

        // 只取一次快照，避免服务端持续推送日志。
        send(C2S_UNREGISTER, new CompoundTag());
        metadataReceived = false;
    }

    private static void send(int kind, CompoundTag nbt) {
        ClientPlayNetworking.send(new Payload(kind, nbt));
    }

    private static void report(Minecraft client, CompoundTag tpsTag, CompoundTag mobTag) {
        double tps = Double.NaN;
        double mspt = Double.NaN;
        if (tpsTag != null) {
            tps = tpsTag.getDoubleOr("tps", Double.NaN);
            mspt = tpsTag.getDoubleOr("mspt", Double.NaN);
        }
        MobStats stats = mobTag == null ? null : parseMobStats(mobTag);
        report(client, tps, mspt, !Double.isNaN(tps), stats);
    }

    private static void report(Minecraft client, double tps, double mspt,
                               boolean hasTps, MobStats stats) {
        if (!hasTps && TpsMonitor.hasFreshData()) {
            tps = TpsMonitor.getTps();
            mspt = TpsMonitor.getMspt();
            hasTps = true;
        }
        if (stats == null) {
            stats = statsFromCarpet();
        }

        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("===== worldtest =====").withStyle(ChatFormatting.GOLD));

        boolean tpsOk = true;
        if (hasTps) {
            String line = Double.isNaN(mspt)
                    ? String.format(Locale.ROOT, "TPS %.2f", tps)
                    : String.format(Locale.ROOT, "TPS %.2f   MSPT %.2f", tps, mspt);
            tpsOk = tps >= 19.5 && (Double.isNaN(mspt) || mspt <= 50.0);
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal(line).withStyle(tpsOk ? ChatFormatting.GREEN : ChatFormatting.RED));
        }

        int players = onlinePlayerCount(client);
        double perPlayer = Double.NaN;
        boolean peaceOk = false;
        if (stats != null) {
            perPlayer = players > 0 ? (double) stats.hostile() / players : Double.NaN;
            peaceOk = players > 0 && perPlayer > 70.0;
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal(String.format(Locale.ROOT,
                                    "实体 %d   敌对 %d/%d   每玩家 %s",
                                    stats.total(), stats.hostile(), stats.hostileCap(),
                                    players > 0
                                            ? String.format(Locale.ROOT, "%.1f", perPlayer)
                                            : "无法计算"))
                            .withStyle(ChatFormatting.WHITE));
        }

        if (TpsMonitor.hasFreshEidData()) {
            double speed = TpsMonitor.getEidSpeed();
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal(Double.isNaN(speed)
                                    ? "实体增速 暂未采样"
                                    : String.format(Locale.ROOT, "实体增速 %.1f/s", speed))
                            .withStyle(ChatFormatting.WHITE));
        }

        if (!hasTps && stats == null && !TpsMonitor.hasFreshEidData()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("分析：未获取到可用数据").withStyle(ChatFormatting.GRAY));
            return;
        }

        StringBuilder analysis = new StringBuilder("分析：");
        ChatFormatting color;
        if (hasTps) {
            analysis.append(tpsOk ? "性能正常" : "性能偏低");
        }
        if (stats != null) {
            if (hasTps) {
                analysis.append(" | ");
            }
            if (players <= 0) {
                analysis.append("伪和平无法判断（无在线玩家）");
                color = ChatFormatting.GRAY;
            } else if (peaceOk) {
                analysis.append("伪和平正常");
                color = tpsOk ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
            } else {
                analysis.append("伪和平失效中");
                color = ChatFormatting.RED;
            }
        } else {
            if (hasTps) {
                analysis.append(" | ");
            }
            analysis.append("mobcap 数据不足");
            color = ChatFormatting.GRAY;
        }
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal(analysis.toString()).withStyle(color));
    }

    private static int onlinePlayerCount(Minecraft client) {
        if (client.getConnection() == null) {
            return 0;
        }
        return client.getConnection().getOnlinePlayers().size();
    }

    /** Carpet 的 /log mobcaps 页脚只有 8 组数字，顺序与 MobCategory 枚举一致。 */
    private static MobStats statsFromCarpet() {
        TpsMonitor.MobCaps caps = TpsMonitor.getMobcaps();
        if (caps == null) {
            return null;
        }
        int total = 0;
        for (int current : caps.current()) {
            total += Math.max(0, current);
        }
        int hostile = Math.max(0, caps.current()[0]);
        int hostileCap = Math.max(0, caps.cap()[0]);
        return new MobStats(total, hostile, hostileCap);
    }

    private static MobStats parseMobStats(CompoundTag mobTag) {
        int total = 0;
        int hostile = 0;
        int hostileCap = 0;

        for (String dimension : mobTag.keySet()) {
            CompoundTag dim = mobTag.getCompound(dimension).orElse(null);
            if (dim == null) {
                continue;
            }
            ListTag caps = dim.getList("cap_data").orElse(null);
            if (caps == null) {
                continue;
            }
            for (int i = 0; i < caps.size(); i++) {
                CompoundTag cap = caps.getCompound(i).orElse(null);
                if (cap == null) {
                    continue;
                }
                int current = Math.max(0, cap.getIntOr("current", 0));
                int max = Math.max(0, cap.getIntOr("cap", 0));
                total += current;
                if (i == 0) {
                    hostile += current;
                    hostileCap += max;
                }
            }
        }
        return new MobStats(total, hostile, hostileCap);
    }

    private record MobStats(int total, int hostile, int hostileCap) {
        double occupancy() {
            return hostileCap <= 0 ? 0.0 : (hostile * 100.0 / hostileCap);
        }
    }

    /**
     * MiniHUD 已经解析好的数据快照。没有 MiniHUD 时不会走到这里。
     */
    private record MiniHudSnapshot(double tps, double mspt, boolean hasTps,
                                   MobStats stats, boolean hasMob) {
        static MiniHudSnapshot read() {
            try {
                double tps = Double.NaN;
                double mspt = Double.NaN;
                boolean hasTps = false;

                // MiniHUD 把 Servux 的 tps logger 缓存在 malilib 的 TickUtils 中，
                // 不是 DataStorage（DataStorage 只处理 Carpet 页脚和单机 TPS）。
                try {
                    Class<?> tickClass = Class.forName("fi.dy.masa.malilib.util.time.TickUtils");
                    if ((boolean) tickClass.getMethod("hasServuxData").invoke(null)) {
                        tps = (double) tickClass.getMethod("getDirectTPS").invoke(null);
                        mspt = (double) tickClass.getMethod("getDirectMSPT").invoke(null);
                        hasTps = true;
                    }
                } catch (ReflectiveOperationException ignored) {
                    // malilib 版本没有 TickUtils 时，退回 DataStorage 的 Carpet/单机数据。
                }

                if (!hasTps) {
                    Class<?> storageClass = Class.forName("fi.dy.masa.minihud.util.DataStorage");
                    Object storage = storageClass.getMethod("getInstance").invoke(null);
                    if ((boolean) storageClass.getMethod("hasTPSData").invoke(storage)) {
                        tps = (double) storageClass.getMethod("getServerTPS").invoke(storage);
                        mspt = (double) storageClass.getMethod("getServerMSPT").invoke(storage);
                        hasTps = true;
                    }
                }

                MobStats stats = readMobStats();
                return new MiniHudSnapshot(tps, mspt, hasTps, stats, stats != null);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        private static MobStats readMobStats() {
            try {
                Class<?> storageClass = Class.forName("fi.dy.masa.minihud.util.DataStorage");
                Object storage = storageClass.getMethod("getInstance").invoke(null);
                Object handler = storageClass.getMethod("getMobCapData").invoke(storage);
                Object mobCap = handler.getClass().getMethod("getMobCapData").invoke(handler);
                boolean valid = (boolean) mobCap.getClass().getMethod("getHasValidData").invoke(mobCap);
                if (!valid) {
                    return null;
                }

                Class<?> categoryClass = Class.forName("fi.dy.masa.minihud.data.MobCapData$EntityCategory");
                Object[] categories = categoryClass.getEnumConstants();
                Method getCap = mobCap.getClass().getMethod("getCap", categoryClass);
                int total = 0;
                int hostile = 0;
                int hostileCap = 0;
                for (Object category : categories) {
                    Object cap = getCap.invoke(mobCap, category);
                    int current = (int) cap.getClass().getMethod("getCurrent").invoke(cap);
                    int max = (int) cap.getClass().getMethod("getCap").invoke(cap);
                    total += Math.max(0, current);
                    if (category instanceof Enum<?> e && "MONSTER".equals(e.name())) {
                        hostile = Math.max(0, current);
                        hostileCap = Math.max(0, max);
                    }
                }
                return new MobStats(total, hostile, hostileCap);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        boolean hasAnyData() {
            return hasTps || hasMob;
        }

        boolean hasAllData() {
            return hasTps && hasMob;
        }
    }

    /**
     * 无 MiniHUD 时使用的 Servux hud_metadata 负载。
     *
     * <p>类型 1/2 使用原版 writeNbt/readNbt；7/8/9 使用
     * “int 长度 + gzip(NBT)”格式，且 NBT 根必须是命名根。</p>
     */
    record Payload(int kind, CompoundTag nbt) implements CustomPacketPayload {
        static final StreamCodec<FriendlyByteBuf, Payload> CODEC =
                CustomPacketPayload.codec(Payload::write, Payload::read);

        private static final int MAX_COMPRESSED = 4 * 1024 * 1024;

        static Payload read(FriendlyByteBuf buf) {
            int kind = buf.readVarInt();
            CompoundTag tag;
            if (kind == S2C_METADATA || kind == C2S_METADATA_REQUEST) {
                tag = buf.readNbt();
            } else {
                tag = readCompressedNbt(buf);
            }
            return new Payload(kind, tag == null ? new CompoundTag() : tag);
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeVarInt(kind);
            if (kind == S2C_METADATA || kind == C2S_METADATA_REQUEST) {
                buf.writeNbt(nbt);
            } else {
                writeCompressedNbt(buf, nbt);
            }
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        private static CompoundTag readCompressedNbt(FriendlyByteBuf buf) {
            int length = buf.readInt();
            if (length <= 0 || length > MAX_COMPRESSED) {
                return new CompoundTag();
            }
            byte[] data = new byte[length];
            buf.readBytes(data);
            try (DataInputStream in = new DataInputStream(
                    new GZIPInputStream(new ByteArrayInputStream(data)))) {
                byte rootType = in.readByte();
                if (rootType != CompoundTag.TAG_COMPOUND) {
                    return new CompoundTag();
                }
                in.readUTF();
                return CompoundTag.TYPE.load(in, NbtAccounter.unlimitedHeap());
            } catch (IOException e) {
                return new CompoundTag();
            }
        }

        private static void writeCompressedNbt(FriendlyByteBuf buf, CompoundTag tag) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
                out.writeByte(tag.getId());
                out.writeUTF("");
                tag.write(out);
            } catch (IOException e) {
                buf.writeInt(0);
                return;
            }
            byte[] data = bytes.toByteArray();
            buf.writeInt(data.length);
            buf.writeBytes(data);
        }
    }
}
