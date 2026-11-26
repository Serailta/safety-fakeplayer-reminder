package com.wong.safety;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 假人分享：压缩后按聊天长度拆片，接收端重组为可点击的召唤/收藏/导入消息。
 */
final class ShareChatHandler {
    private static final Pattern PART = Pattern.compile(
            "^(?:<[^>]{1,32}>\\s*)?([A-Za-z0-9_]{1,16}) 假人(\\d{1,2})/(\\d{1,2}) "
                    + "([A-Za-z0-9]{6,8}):([A-Za-z0-9_-]{1,220})$");
    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_]{1,64}$");
    private static final int CHUNK = 200;
    private static final int MAX_PARTS = 8;
    private static final int MAX_ACTIONS = 4;
    private static final int MAX_SHARE_ENTRIES = 32;
    private static final int MAX_PARTIALS = 48;
    private static final long PARTIAL_TTL_MS = 120_000L;
    private static final long SEND_INTERVAL_MS = 220L;
    private static final long CLEANUP_INTERVAL_MS = 5_000L;

    private static final Map<String, ShareEntry> SHARES =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ShareEntry> eldest) {
                    return size() > MAX_SHARE_ENTRIES;
                }
            };
    private static final Map<String, Partial> PARTIALS = new LinkedHashMap<>();
    private static final Deque<String> OUTBOX = new ArrayDeque<>();
    private static long lastSendAt;
    private static long lastCleanupAt;

    private ShareChatHandler() {
    }

    static void register() {
        ClientReceiveMessageEvents.ALLOW_CHAT.register(
                (message, signedMessage, sender, params, receptionTimestamp) -> onReceive(message));
    }

    static void reset() {
        OUTBOX.clear();
        PARTIALS.clear();
        SHARES.clear();
        lastSendAt = 0L;
        lastCleanupAt = 0L;
    }

    static void share(Minecraft client, String target, String note, List<String> actions) {
        if (client == null || client.player == null || client.player.connection == null
                || target == null || target.isBlank()) {
            return;
        }
        String cleanTarget = target.trim();
        if (!SAFE_NAME.matcher(cleanTarget).matches()) {
            return;
        }
        String cleanNote = note == null ? "" : note.replace("]", "").replace("[", "").trim();
        if (cleanNote.length() > 80) {
            cleanNote = cleanNote.substring(0, 80);
        }
        List<String> suffixes = actionSuffixes(cleanTarget, actions);

        String payload;
        try {
            payload = encode(new ShareEntry(cleanTarget, cleanNote, suffixes));
        } catch (IOException | RuntimeException ex) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "假人分享编码失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
            return;
        }
        List<String> chunks = split(payload, CHUNK);
        if (chunks.size() > MAX_PARTS) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "假人分享内容过长，无法发送。").withStyle(ChatFormatting.RED));
            return;
        }
        String sender = client.player.getGameProfile().name();
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        if (chunks.size() > 1) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "分享较长，将拆分为 " + chunks.size() + " 条发送。")
                    .withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < chunks.size(); i++) {
            OUTBOX.add(sender + " 假人" + (i + 1) + "/" + chunks.size() + " " + id + ":" + chunks.get(i));
        }
    }

    static void shareMerged(Minecraft client, List<String> targets) {
        if (client == null || client.player == null || client.player.connection == null || targets == null) {
            return;
        }
        List<String> names = targets.stream().filter(Objects::nonNull).map(String::trim)
                .filter(name -> SAFE_NAME.matcher(name).matches()).distinct().limit(8).toList();
        if (names.isEmpty()) {
            return;
        }
        String joined = String.join(",", names);
        String payload;
        try {
            payload = encode(new ShareEntry(joined, "", List.of()));
        } catch (IOException | RuntimeException ex) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "合并分享编码失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
            return;
        }
        List<String> chunks = split(payload, CHUNK);
        if (chunks.size() > MAX_PARTS) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "合并分享内容过长，请减少选择。").withStyle(ChatFormatting.RED));
            return;
        }
        String sender = client.player.getGameProfile().name();
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        for (int i = 0; i < chunks.size(); i++) {
            OUTBOX.add(sender + " 假人" + (i + 1) + "/" + chunks.size() + " " + id + ":" + chunks.get(i));
        }
    }

    static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - lastCleanupAt >= CLEANUP_INTERVAL_MS) {
            lastCleanupAt = now;
            cleanupPartials();
        }
        if (client == null || client.player == null || client.player.connection == null || OUTBOX.isEmpty()) {
            return;
        }
        if (now - lastSendAt < SEND_INTERVAL_MS) {
            return;
        }
        lastSendAt = now;
        client.player.connection.sendChat(OUTBOX.poll());
    }

    /** 返回 true 表示保留原版消息，false 表示已被本模组替换。 */
    private static boolean onReceive(Component message) {
        if (message == null) {
            return true;
        }
        Matcher matcher = PART.matcher(message.getString());
        if (!matcher.matches()) {
            return true;
        }
        int part;
        int total;
        try {
            part = Integer.parseInt(matcher.group(2));
            total = Integer.parseInt(matcher.group(3));
        } catch (NumberFormatException ex) {
            return true;
        }
        if (total < 1 || total > MAX_PARTS || part < 1 || part > total) {
            return true;
        }

        String sender = matcher.group(1);
        String shareId = matcher.group(4);
        String chunk = matcher.group(5);
        String key = sender.toLowerCase(Locale.ROOT) + "|" + shareId;
        cleanupPartials();

        Partial partial = PARTIALS.get(key);
        if (partial == null || partial.total != total) {
            while (PARTIALS.size() >= MAX_PARTIALS) {
                PARTIALS.remove(PARTIALS.keySet().iterator().next());
            }
            partial = new Partial(total);
            PARTIALS.put(key, partial);
        }
        if (partial.chunks[part - 1] == null) {
            partial.chunks[part - 1] = chunk;
            partial.received++;
            partial.lastAt = System.currentTimeMillis();
        }
        if (partial.received == total) {
            PARTIALS.remove(key);
            ShareEntry entry = decode(String.join("", partial.chunks));
            if (entry != null) {
                Minecraft client = Minecraft.getInstance();
                client.execute(() -> {
                    SHARES.put(shareId, entry);
                    showShare(client, sender, entry.target, entry.note, entry.actions, shareId);
                });
            }
        } else if (partial.received == 1 && total > 1) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "正在接收假人分享（共 " + total + " 片）…").withStyle(ChatFormatting.GRAY)));
        }
        return false;
    }

    private static void cleanupPartials() {
        long now = System.currentTimeMillis();
        PARTIALS.entrySet().removeIf(entry -> now - entry.getValue().lastAt > PARTIAL_TTL_MS);
    }

    private static void showShare(Minecraft client, String sender, String target, String note,
                                  List<String> actions, String id) {
        if (client.gui == null) {
            return;
        }
        MutableComponent line = Component.literal("[" + sender + "] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("分享了 ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("[" + target + "]").withStyle(ChatFormatting.AQUA));
        if (note != null && !note.isBlank()) {
            line.append(Component.literal(" [" + note + "]").withStyle(ChatFormatting.YELLOW));
        }
        if (actions != null && !actions.isEmpty()) {
            String detail = String.join("；", actions);
            line.append(Component.literal("  收藏动作 " + actions.size() + " 个")
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.DARK_AQUA)
                            .withHoverEvent(new HoverEvent.ShowText(Component.literal(detail)))));
        }

        MutableComponent buttons = Component.literal("  ")
                .append(clickable("[召唤]", "/staFakeplayer ss " + id,
                        "把 " + target + " 下线后召唤到你身边"))
                .append(Component.literal("  "))
                .append(clickable("[接收]", "/staFakeplayer cmp " + id,
                        "接收分享；若已收藏同名假人则打开对比"));
        line.append("\n").append(buttons);
        client.gui.chatListener().handleSystemMessage(line, false);
    }

    static void discard(String id) {
        if (id != null) {
            SHARES.remove(id);
        }
    }

    static boolean compareById(Minecraft client, String id) {
        ShareEntry entry = SHARES.get(id);
        if (entry == null || client == null) {
            return false;
        }
        if (!FakePlayerMenu.isFavorite(entry.target)) {
            FakePlayerMenu.addFavorite(entry.target);
            FakePlayerMenu.setTag(entry.target, entry.note);
            FakePlayerMenu.replaceFavoriteActions(entry.target, incomingCommands(entry));
            discard(id);
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                            "已接收假人卡片：" + entry.target)
                    .withStyle(ChatFormatting.GREEN));
            return true;
        }
        client.setScreenAndShow(new CardImportConflictScreen(entry.target, "分享", entry.note,
                entry.actions, id));
        return true;
    }

    private static List<String> incomingCommands(ShareEntry entry) {
        List<String> commands = new ArrayList<>();
        for (String suffix : entry.actions) {
            if (suffix == null || suffix.isBlank()) {
                continue;
            }
            String clean = suffix.trim();
            if (clean.startsWith("/")) {
                clean = clean.substring(1).trim();
            }
            commands.add("player " + entry.target + " " + clean);
        }
        return commands;
    }

    static boolean summonById(Minecraft client, String id) {
        ShareEntry entry = SHARES.get(id);
        if (entry == null) {
            return false;
        }
        FakePlayerMenu.queueSummon(client, java.util.Arrays.asList(entry.target.split(",")));
        return true;
    }

    static boolean favoriteById(Minecraft client, String id) {
        ShareEntry entry = SHARES.get(id);
        if (entry == null) {
            return false;
        }
        int added = 0;
        for (String target : entry.target.split(",")) {
            if (FakePlayerMenu.addFavorite(target)) {
                added++;
            }
        }
        SafetyFakeplayerReminder.sendChat(client, Component.literal(
                        "已收藏 " + added + " 个假人：" + entry.target)
                .withStyle(added > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return true;
    }

    static boolean importActions(Minecraft client, String id) {
        ShareEntry entry = SHARES.get(id);
        if (entry == null) {
            return false;
        }
        int added = 0;
        for (String suffix : entry.actions) {
            if (FakePlayerMenu.addFavoriteAction(entry.target,
                    "player " + entry.target + " " + suffix)) {
                added++;
            }
        }
        FakePlayerManagementScreen.refreshCurrentAfterImport();
        int shared = entry.actions.size();
        String countText = added == shared
                ? "已导入 " + added + " 个收藏动作"
                : (added == 0
                ? "分享中的 " + shared + " 个动作均已在收藏中"
                : "已导入 " + added + " 个动作（分享共 " + shared + " 个，其余已存在）");
        SafetyFakeplayerReminder.sendChat(client, Component.literal(
                        countText + " 到 " + entry.target)
                .withStyle(added > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return true;
    }

    private static List<String> actionSuffixes(String target, List<String> actions) {
        List<String> result = new ArrayList<>();
        if (actions == null) {
            return result;
        }
        String prefix = ("player " + target + " ").toLowerCase(Locale.ROOT);
        for (String raw : actions) {
            String clean = cleanSuffix(raw);
            if (clean.isEmpty()) {
                continue;
            }
            String lower = clean.toLowerCase(Locale.ROOT);
            if (lower.startsWith(prefix)) {
                clean = clean.substring(prefix.length()).trim();
            } else if (lower.startsWith("player ")) {
                int space = clean.indexOf(' ', 7);
                if (space > 0) {
                    clean = clean.substring(space + 1).trim();
                }
            }
            if (clean.isEmpty()) {
                continue;
            }
            result.add(clean);
            if (result.size() >= MAX_ACTIONS) {
                break;
            }
        }
        return result;
    }

    private static String cleanSuffix(String value) {
        if (value == null) {
            return "";
        }
        String clean = value.replace("]", "").replace("[", "")
                .replace(";", ",").trim();
        if (clean.startsWith("/")) {
            clean = clean.substring(1).trim();
        }
        return clean;
    }

    private static List<String> split(String value, int size) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < value.length(); i += size) {
            parts.add(value.substring(i, Math.min(value.length(), i + size)));
        }
        return parts;
    }

    private static String encode(ShareEntry entry) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(gzip)) {
            out.writeByte(1);
            out.writeUTF(entry.target);
            out.writeUTF(entry.note == null ? "" : entry.note);
            out.writeByte(entry.actions.size());
            for (String action : entry.actions) {
                out.writeUTF(action);
            }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    private static ShareEntry decode(String payload) {
        try {
            byte[] raw = Base64.getUrlDecoder().decode(payload);
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(raw)))) {
                int version = in.readByte();
                if (version != 1) {
                    return null;
                }
                String target = in.readUTF();
                String note = in.readUTF();
                int count = Math.min(MAX_ACTIONS, in.readUnsignedByte());
                List<String> actions = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    String action = in.readUTF();
                    if (!action.isBlank()) {
                        actions.add(action);
                    }
                }
                if (target == null || !target.matches("^[A-Za-z0-9_,]{1,512}$")) {
                    return null;
                }
                return new ShareEntry(target, note, actions);
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static MutableComponent clickable(String label, String command, String hover) {
        return Component.literal(label).withStyle(Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private static final class Partial {
        final int total;
        final String[] chunks;
        int received;
        long lastAt = System.currentTimeMillis();

        Partial(int total) {
            this.total = total;
            this.chunks = new String[total];
        }
    }

    private record ShareEntry(String target, String note, List<String> actions) {
    }
}
