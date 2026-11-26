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
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** 假人任务的公共聊天分享：压缩后按聊天长度拆片，接收端重组。 */
final class TaskShareHandler {
    private static final Pattern PART = Pattern.compile(
            "^(?:<[^>]{1,32}>\\s*)?([A-Za-z0-9_]{1,16}) 任务(\\d{1,2})/(\\d{1,2}) "
                    + "([A-Za-z0-9]{4,8}):([A-Za-z0-9_-]{1,220})$");
    private static final Pattern GROUP_PART = Pattern.compile(
            "^(?:<[^>]{1,32}>\\s*)?([A-Za-z0-9_]{1,16}) 任务组(\\d{1,2})/(\\d{1,2}) "
                    + "([A-Za-z0-9]{4,8}):([A-Za-z0-9_-]{1,360})$");
    private static final Pattern COMBO_PART = Pattern.compile(
            "^(?:<[^>]{1,32}>\\s*)?([A-Za-z0-9_]{1,16}) 组合(\\d{1,2})/(\\d{1,2}) "
                    + "([A-Za-z0-9]{4,8}):([A-Za-z0-9_-]{1,360})$");
    private static final int CHUNK = 200;
    private static final int MAX_PARTS = 16;
    private static final int MAX_ENTRIES = 32;
    private static final int MAX_PARTIALS = 48;
    private static final long PARTIAL_TTL_MS = 120_000L;
    private static final long SEND_INTERVAL_MS = 220L;
    private static final long CLEANUP_INTERVAL_MS = 5_000L;

    private static final Map<String, FakePlayerTask> ENTRIES =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, FakePlayerTask> eldest) {
                    return size() > MAX_ENTRIES;
                }
            };
    private static final Map<String, GroupEntry> GROUP_ENTRIES =
            new LinkedHashMap<>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, GroupEntry> eldest) {
                    return size() > 16;
                }
            };
    private static final Map<String, ComboEntry> COMBO_ENTRIES =
            new LinkedHashMap<>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ComboEntry> eldest) {
                    return size() > 16;
                }
            };
    private static final Map<String, Partial> PARTIALS = new LinkedHashMap<>();
    private static final Deque<String> OUTBOX = new ArrayDeque<>();
    private static long lastSendAt;
    private static long lastCleanupAt;

    private TaskShareHandler() {
    }

    static void register() {
        ClientReceiveMessageEvents.ALLOW_CHAT.register(
                (message, signedMessage, sender, params, receptionTimestamp) -> onReceive(message));
    }

    static void reset() {
        OUTBOX.clear();
        PARTIALS.clear();
        ENTRIES.clear();
        GROUP_ENTRIES.clear();
        lastSendAt = 0L;
        lastCleanupAt = 0L;
    }

    static void share(Minecraft client, FakePlayerTask task) {
        if (client == null || client.player == null || client.player.connection == null || task == null) {
            return;
        }
        String payload;
        try {
            payload = encode(task);
        } catch (IOException | RuntimeException ex) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务分享编码失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
            return;
        }
        List<String> chunks = split(payload, CHUNK);
        if (chunks.size() > MAX_PARTS) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务内容过长，无法分享；请减少动作数量或缩短指令。")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        String sender = client.player.getGameProfile().name();
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        if (chunks.size() > 1) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务较长，将拆分为 " + chunks.size() + " 条发送。")
                    .withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < chunks.size(); i++) {
            OUTBOX.add(sender + " 任务" + (i + 1) + "/" + chunks.size() + " " + id + ":" + chunks.get(i));
        }
    }

    static void shareGroup(Minecraft client, FakePlayerTaskGroup group) {
        if (client == null || client.player == null || client.player.connection == null || group == null) {
            return;
        }
        List<FakePlayerTask> tasks = new ArrayList<>();
        Map<String, Integer> taskIndex = new LinkedHashMap<>();
        for (FakePlayerTask task : FakePlayerTaskStore.groupTasks(group.id)) {
            if (task != null && tasks.size() < 24 && !taskIndex.containsKey(task.id)) {
                taskIndex.put(task.id, tasks.size());
                tasks.add(task);
            }
        }
        for (FakePlayerTaskCombo combo : FakePlayerTaskStore.groupCombos(group.id)) {
            if (combo == null) {
                continue;
            }
            for (String taskId : combo.taskIds) {
                FakePlayerTask task = FakePlayerTaskStore.find(taskId);
                if (task != null && !taskIndex.containsKey(taskId) && tasks.size() < 24) {
                    taskIndex.put(taskId, tasks.size());
                    tasks.add(task);
                }
            }
        }
        String payload;
        try {
            payload = encodeGroup(group, tasks, taskIndex);
        } catch (IOException | RuntimeException ex) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务组分享编码失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
            return;
        }
        List<String> chunks = split(payload, CHUNK);
        if (chunks.size() > MAX_PARTS) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务组内容过长，无法分享；请减少任务或动作数量。").withStyle(ChatFormatting.RED));
            return;
        }
        String sender = client.player.getGameProfile().name();
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        if (chunks.size() > 1) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "任务组较长，将拆分为 " + chunks.size() + " 条发送。").withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < chunks.size(); i++) {
            OUTBOX.add(sender + " 任务组" + (i + 1) + "/" + chunks.size() + " " + id + ":" + chunks.get(i));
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

    private static boolean onReceive(Component message) {
        if (message == null) {
            return true;
        }
        Matcher matcher = PART.matcher(message.getString());
        if (!matcher.matches()) {
            return onReceiveGroup(message);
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
            String payload = String.join("", partial.chunks);
            FakePlayerTask task = decode(payload);
            Minecraft client = Minecraft.getInstance();
            if (task != null) {
                client.execute(() -> {
                    ENTRIES.put(shareId, task);
                    show(client, sender, task.name, shareId, task.actions.size());
                });
            }
        } else if (partial.received == 1 && total > 1) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "正在接收任务分享（共 " + total + " 片）…").withStyle(ChatFormatting.GRAY)));
        }
        return false;
    }

    private static boolean onReceiveGroup(Component message) {
        Matcher matcher = GROUP_PART.matcher(message.getString());
        if (!matcher.matches()) {
            return onReceiveCombo(message);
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
        String key = "g:" + sender.toLowerCase(Locale.ROOT) + "|" + shareId;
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
            GroupEntry entry = decodeGroup(String.join("", partial.chunks));
            Minecraft client = Minecraft.getInstance();
            if (entry != null) {
                client.execute(() -> {
                    GROUP_ENTRIES.put(shareId, entry);
                    showGroup(client, sender, entry.name, shareId, entry.tasks.size(), entry.combos.size());
                });
            }
        } else if (partial.received == 1 && total > 1) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "正在接收任务组分享（共 " + total + " 片）…").withStyle(ChatFormatting.GRAY)));
        }
        return false;
    }

    private static void showGroup(Minecraft client, String sender, String name, String id, int tasks, int combos) {
        if (client.gui == null) {
            return;
        }
        MutableComponent line = Component.literal("[" + sender + "] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("分享了任务组 ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("[" + name + "]").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("（" + tasks + " 个任务，" + combos + " 个组合） ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("[接收任务组]").withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer rtg " + id))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("点击接收任务组")))));
        client.gui.chatListener().handleSystemMessage(line, false);
    }

    private static String encodeGroup(FakePlayerTaskGroup group, List<FakePlayerTask> tasks,
                                      Map<String, Integer> taskIndex) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(gzip)) {
            out.writeByte(3);
            out.writeUTF(safe(group.name, 24));
            int count = Math.min(24, tasks == null ? 0 : tasks.size());
            out.writeByte(count);
            for (int i = 0; i < count; i++) {
                out.writeUTF(encode(tasks.get(i)));
            }
            List<FakePlayerTaskCombo> combos = FakePlayerTaskStore.groupCombos(group.id);
            int comboCount = Math.min(24, combos.size());
            out.writeByte(comboCount);
            for (int c = 0; c < comboCount; c++) {
                FakePlayerTaskCombo combo = combos.get(c);
                out.writeUTF(safe(combo.name, 32));
                out.writeInt(clamp(combo.repeatCount, 0, 999));
                out.writeBoolean(combo.uniformDelay);
                out.writeInt(clamp(combo.delayTicks, 0, 72000));
                List<int[]> members = new ArrayList<>();
                for (int i = 0; i < combo.taskIds.size(); i++) {
                    Integer index = taskIndex.get(combo.taskIds.get(i));
                    if (index != null) {
                        members.add(new int[]{index, clamp(combo.delayFor(i), 0, 72000)});
                    }
                }
                int memberCount = Math.min(24, members.size());
                out.writeByte(memberCount);
                for (int i = 0; i < memberCount; i++) {
                    out.writeInt(members.get(i)[0]);
                    out.writeInt(members.get(i)[1]);
                }
            }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    private static GroupEntry decodeGroup(String payload) {
        try {
            byte[] raw = Base64.getUrlDecoder().decode(payload);
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(raw)))) {
                int version = in.readByte();
                if (version != 2 && version != 3) {
                    return null;
                }
                String name = safe(in.readUTF(), 24);
                int count = Math.min(24, in.readUnsignedByte());
                List<FakePlayerTask> tasks = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    FakePlayerTask task = decode(in.readUTF());
                    if (task != null) {
                        tasks.add(task);
                    }
                }
                List<FakePlayerTaskCombo> combos = new ArrayList<>();
                if (version >= 3) {
                    int comboCount = Math.min(24, in.readUnsignedByte());
                    for (int c = 0; c < comboCount; c++) {
                        FakePlayerTaskCombo combo = new FakePlayerTaskCombo();
                        combo.name = safe(in.readUTF(), 32);
                        combo.repeatCount = clamp(in.readInt(), 0, 999);
                        combo.uniformDelay = in.readBoolean();
                        combo.delayTicks = clamp(in.readInt(), 0, 72000);
                        int members = Math.min(24, in.readUnsignedByte());
                        for (int i = 0; i < members; i++) {
                            combo.taskIds.add("#" + in.readInt());
                            combo.memberDelays.add(clamp(in.readInt(), 0, 72000));
                        }
                        combos.add(combo);
                    }
                }
                return new GroupEntry(name, tasks, combos);
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static boolean onReceiveCombo(Component message) {
        Matcher matcher = COMBO_PART.matcher(message.getString());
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
        String key = "c:" + sender.toLowerCase(Locale.ROOT) + "|" + shareId;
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
            ComboEntry entry = decodeCombo(String.join("", partial.chunks));
            Minecraft client = Minecraft.getInstance();
            if (entry != null) {
                client.execute(() -> {
                    COMBO_ENTRIES.put(shareId, entry);
                    showCombo(client, sender, entry.combo.name, shareId, entry.tasks.size());
                });
            }
        } else if (partial.received == 1 && total > 1) {
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "正在接收组合分享（共 " + total + " 片）…").withStyle(ChatFormatting.GRAY)));
        }
        return false;
    }

    static void shareCombo(Minecraft client, FakePlayerTaskCombo combo) {
        if (client == null || client.player == null || client.player.connection == null || combo == null) {
            return;
        }
        List<FakePlayerTask> tasks = FakePlayerTaskStore.comboTasks(combo);
        String payload;
        try {
            payload = encodeCombo(combo, tasks);
        } catch (IOException | RuntimeException ex) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "组合分享编码失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
            return;
        }
        List<String> chunks = split(payload, CHUNK);
        if (chunks.size() > MAX_PARTS) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "组合内容过长，无法分享；请减少任务或动作数量。").withStyle(ChatFormatting.RED));
            return;
        }
        String sender = client.player.getGameProfile().name();
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        if (chunks.size() > 1) {
            SafetyFakeplayerReminder.sendChat(client, Component.literal(
                    "组合较长，将拆分为 " + chunks.size() + " 条发送。").withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < chunks.size(); i++) {
            OUTBOX.add(sender + " 组合" + (i + 1) + "/" + chunks.size() + " " + id + ":" + chunks.get(i));
        }
    }

    private static String encodeCombo(FakePlayerTaskCombo combo, List<FakePlayerTask> tasks) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(gzip)) {
            out.writeByte(1);
            out.writeUTF(safe(combo.name, 24));
            out.writeInt(Math.max(0, combo.repeatCount));
            out.writeBoolean(combo.uniformDelay);
            out.writeInt(Math.max(0, combo.delayTicks));
            int count = Math.min(24, tasks == null ? 0 : tasks.size());
            out.writeByte(count);
            for (int i = 0; i < count; i++) {
                out.writeUTF(encode(tasks.get(i)));
                out.writeInt(Math.max(0, combo.delayFor(i)));
            }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    private static ComboEntry decodeCombo(String payload) {
        try {
            byte[] raw = Base64.getUrlDecoder().decode(payload);
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(raw)))) {
                if (in.readByte() != 1) {
                    return null;
                }
                FakePlayerTaskCombo combo = new FakePlayerTaskCombo();
                combo.name = safe(in.readUTF(), 24);
                combo.repeatCount = clamp(in.readInt(), 0, 999);
                combo.uniformDelay = in.readBoolean();
                combo.delayTicks = clamp(in.readInt(), 0, 72000);
                int count = Math.min(24, in.readUnsignedByte());
                List<FakePlayerTask> tasks = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    FakePlayerTask task = decode(in.readUTF());
                    int delay = clamp(in.readInt(), 0, 72000);
                    if (task != null) {
                        tasks.add(task);
                        combo.memberDelays.add(delay);
                    }
                }
                combo.fillMissingDelays();
                return new ComboEntry(combo, tasks);
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    static boolean receiveComboById(Minecraft client, String id) {
        ComboEntry entry = id == null ? null : COMBO_ENTRIES.get(id);
        if (entry == null || client == null) {
            return false;
        }
        COMBO_ENTRIES.remove(id);
        FakePlayerTaskCombo combo = entry.combo.copy();
        combo.id = UUID.randomUUID().toString();
        combo.name = uniqueComboName(entry.combo.name);
        combo.taskIds.clear();
        combo.memberDelays.clear();
        for (FakePlayerTask source : entry.tasks) {
            FakePlayerTask copy = source.copy();
            copy.id = UUID.randomUUID().toString();
            copy.name = FakePlayerTaskStore.uniqueCopyName(source.name);
            copy.groupId = "";
            FakePlayerTaskStore.tasks().add(copy);
            combo.taskIds.add(copy.id);
            combo.memberDelays.add(20);
        }
        for (int i = 0; i < combo.memberDelays.size(); i++) {
            int delay = i < entry.combo.memberDelays.size() ? entry.combo.memberDelays.get(i) : 20;
            combo.memberDelays.set(i, clamp(delay, 0, 72000));
        }
        FakePlayerTaskStore.combos().add(combo);
        FakePlayerTaskStore.save();
        SafetyFakeplayerReminder.sendChat(client, Component.literal(
                        "已接收组合：" + combo.name + "（" + entry.tasks.size() + " 个任务）。")
                .withStyle(ChatFormatting.GREEN));
        return true;
    }

    private static String uniqueComboName(String base) {
        String source = base == null || base.isBlank() ? "组合执行" : base.trim();
        boolean exists = FakePlayerTaskStore.combos().stream()
                .anyMatch(combo -> combo != null && source.equals(combo.name));
        if (!exists) {
            return source;
        }
        int suffix = 1;
        while (true) {
            String candidate = source + " +" + suffix;
            boolean used = FakePlayerTaskStore.combos().stream()
                    .anyMatch(combo -> combo != null && candidate.equals(combo.name));
            if (!used) {
                return candidate;
            }
            suffix++;
        }
    }

    private static void showCombo(Minecraft client, String sender, String name, String id, int tasks) {
        if (client.gui == null) {
            return;
        }
        MutableComponent line = Component.literal("[" + sender + "] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("分享了组合执行 ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("[" + name + "]").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("（" + tasks + " 个任务） ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("[接收组合]").withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer rc " + id))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("点击接收组合")))));
        client.gui.chatListener().handleSystemMessage(line, false);
    }

    private static void cleanupPartials() {
        long now = System.currentTimeMillis();
        PARTIALS.entrySet().removeIf(entry -> now - entry.getValue().lastAt > PARTIAL_TTL_MS);
    }

    private static void show(Minecraft client, String sender, String name, String id, int actions) {
        if (client.gui == null) {
            return;
        }
        MutableComponent line = Component.literal("[" + sender + "] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("分享了假人任务 ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("[" + safe(name, 32) + "]").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("  动作 " + actions + " 个").withStyle(ChatFormatting.DARK_AQUA));
        line.append("  ").append(Component.literal("[接收任务]").withStyle(Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer rt " + id))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                        "把该任务复制到本地任务列表，不会自动开始")))));
        client.gui.chatListener().handleSystemMessage(line, false);
    }

    static boolean receiveById(Minecraft client, String id) {
        FakePlayerTask source = ENTRIES.get(id);
        if (source == null || client == null) {
            return false;
        }
        FakePlayerTask copy = source.copy();
        copy.id = UUID.randomUUID().toString();
        copy.name = copy.name == null || copy.name.isBlank()
                ? FakePlayerTaskStore.nextTaskName() : copy.name.trim();
        FakePlayerTask local = FakePlayerTaskStore.findByName(copy.name);
        if (local != null) {
            client.execute(() -> client.setScreenAndShow(
                    new TaskImportConflictScreen(local, copy, id)));
            return true;
        }
        ENTRIES.remove(id);
        FakePlayerTaskStore.add(copy);
        FakePlayerTaskStore.save();
        SafetyFakeplayerReminder.sendChat(client, Component.literal(
                        "已接收任务：" + copy.name + "，请到假人任务列表查看。")
                .withStyle(ChatFormatting.GREEN));
        return true;
    }

    static boolean receiveGroupById(Minecraft client, String id) {
        GroupEntry entry = id == null ? null : GROUP_ENTRIES.get(id);
        if (entry == null || client == null) {
            return false;
        }
        FakePlayerTaskGroup local = findGroupByName(entry.name);
        if (local != null) {
            client.execute(() -> client.setScreenAndShow(new GroupImportConflictScreen(entry, local, id)));
            return true;
        }
        return applyGroup(entry, id, uniqueGroupName(entry.name));
    }

    private static FakePlayerTaskGroup findGroupByName(String name) {
        if (name == null) {
            return null;
        }
        for (FakePlayerTaskGroup group : FakePlayerTaskStore.groups()) {
            if (group != null && name.equals(group.name)) {
                return group;
            }
        }
        return null;
    }

    static void keepBothGroup(GroupEntry entry, String id) {
        if (entry != null) {
            applyGroup(entry, id, uniqueGroupName(entry.name));
        }
    }

    private static boolean applyGroup(GroupEntry entry, String id, String name) {
        GROUP_ENTRIES.remove(id);
        FakePlayerTaskGroup group = new FakePlayerTaskGroup();
        group.name = name;
        FakePlayerTaskStore.groups().add(group);
        List<String> newTaskIds = new ArrayList<>();
        for (FakePlayerTask source : entry.tasks) {
            FakePlayerTask copy = source.copy();
            copy.id = UUID.randomUUID().toString();
            copy.name = FakePlayerTaskStore.uniqueCopyName(source.name);
            copy.groupId = group.id;
            FakePlayerTaskStore.tasks().add(copy);
            newTaskIds.add(copy.id);
        }
        int importedCombos = 0;
        for (FakePlayerTaskCombo source : entry.combos) {
            FakePlayerTaskCombo copy = source.copy();
            copy.id = UUID.randomUUID().toString();
            copy.name = FakePlayerTaskStore.uniqueComboName(source.name);
            copy.groupId = group.id;
            List<String> mapped = new ArrayList<>();
            for (String ref : source.taskIds) {
                int index = parseIndex(ref);
                if (index >= 0 && index < newTaskIds.size()) {
                    mapped.add(newTaskIds.get(index));
                }
            }
            copy.taskIds = mapped;
            copy.fillMissingDelays();
            FakePlayerTaskStore.combos().add(copy);
            importedCombos++;
        }
        FakePlayerTaskStore.save();
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            final int comboCount = importedCombos;
            client.execute(() -> SafetyFakeplayerReminder.sendChat(client, Component.literal(
                            "已接收任务组：" + name + "（" + entry.tasks.size() + " 个任务，"
                                    + comboCount + " 个组合）。")
                    .withStyle(ChatFormatting.GREEN)));
            client.execute(() -> client.setScreenAndShow(new FakePlayerTaskListScreen()));
        }
        return true;
    }

    static void mergeGroup(GroupEntry entry, String id, FakePlayerTaskGroup local) {
        if (entry == null || local == null) {
            return;
        }
        new GroupMerge(entry, id, local).next();
    }

    private static final class GroupMerge {
        final GroupEntry entry;
        final String shareId;
        final FakePlayerTaskGroup group;
        final Map<Integer, String> resolved = new LinkedHashMap<>();
        int taskIndex;
        int comboIndex;

        GroupMerge(GroupEntry entry, String shareId, FakePlayerTaskGroup group) {
            this.entry = entry;
            this.shareId = shareId;
            this.group = group;
        }

        void next() {
            Minecraft client = Minecraft.getInstance();
            if (client == null) {
                return;
            }
            while (taskIndex < entry.tasks.size()) {
                int index = taskIndex++;
                FakePlayerTask incoming = entry.tasks.get(index).copy();
                incoming.groupId = group.id;
                FakePlayerTask localTask = FakePlayerTaskStore.findByName(incoming.name);
                if (localTask == null) {
                    incoming.id = UUID.randomUUID().toString();
                    incoming.name = FakePlayerTaskStore.uniqueCopyName(incoming.name);
                    FakePlayerTaskStore.tasks().add(incoming);
                    FakePlayerTaskStore.save();
                    resolved.put(index, incoming.id);
                    continue;
                }
                client.setScreenAndShow(new TaskImportConflictScreen(localTask, incoming, shareId, chosen -> {
                    resolved.put(index, chosen == null ? localTask.id : chosen);
                    next();
                }, group.id));
                return;
            }
            while (comboIndex < entry.combos.size()) {
                int index = comboIndex++;
                FakePlayerTaskCombo incoming = entry.combos.get(index).copy();
                incoming.groupId = group.id;
                List<String> mapped = new ArrayList<>();
                for (String ref : incoming.taskIds) {
                    int idx = parseIndex(ref);
                    String taskId = resolved.get(idx);
                    if (taskId != null) {
                        mapped.add(taskId);
                    }
                }
                incoming.taskIds = mapped;
                incoming.fillMissingDelays();
                FakePlayerTaskCombo localCombo = findComboByName(incoming.name);
                if (localCombo == null) {
                    incoming.id = UUID.randomUUID().toString();
                    incoming.name = FakePlayerTaskStore.uniqueComboName(incoming.name);
                    FakePlayerTaskStore.combos().add(incoming);
                    FakePlayerTaskStore.save();
                    continue;
                }
                client.setScreenAndShow(new ComboImportConflictScreen(localCombo, incoming, shareId, chosen -> next(), group.id));
                return;
            }
            FakePlayerTaskStore.save();
            GROUP_ENTRIES.remove(shareId);
            client.execute(() -> {
                SafetyFakeplayerReminder.sendChat(client, Component.literal(
                                "已合并到任务组：" + group.name)
                        .withStyle(ChatFormatting.GREEN));
                client.setScreenAndShow(new FakePlayerTaskListScreen());
            });
        }
    }

    private static FakePlayerTaskCombo findComboByName(String name) {
        if (name == null) {
            return null;
        }
        for (FakePlayerTaskCombo combo : FakePlayerTaskStore.combos()) {
            if (combo != null && name.equals(combo.name)) {
                return combo;
            }
        }
        return null;
    }

    private static String uniqueGroupName(String base) {
        String source = base == null || base.isBlank() ? "任务组" : base.trim();
        boolean exists = FakePlayerTaskStore.groups().stream()
                .anyMatch(group -> group != null && source.equals(group.name));
        if (!exists) {
            return source;
        }
        int suffix = 1;
        while (true) {
            String candidate = source + " +" + suffix;
            boolean used = FakePlayerTaskStore.groups().stream()
                    .anyMatch(group -> group != null && candidate.equals(group.name));
            if (!used) {
                return candidate;
            }
            suffix++;
        }
    }

    private static int parseIndex(String value) {
        if (value == null) {
            return -1;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    static void discard(String id) {
        if (id != null) {
            ENTRIES.remove(id);
            GROUP_ENTRIES.remove(id);
            COMBO_ENTRIES.remove(id);
        }
    }

    private static List<String> split(String value, int size) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < value.length(); i += size) {
            parts.add(value.substring(i, Math.min(value.length(), i + size)));
        }
        return parts;
    }

    private static String encode(FakePlayerTask task) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(gzip)) {
            out.writeByte(2);
            out.writeUTF(safe(task.name, 32));
            out.writeByte(task.type == FakePlayerTask.Type.MULTI ? 1 : 0);
            out.writeUTF(safe(task.botName, 32));
            out.writeUTF(safe(task.prefix, 16));
            out.writeInt(clamp(task.count, 1, 64));
            out.writeInt(clamp(task.repeatCount, 0, 999));
            out.writeBoolean(task.parallel);
            out.writeBoolean(task.uniformDelay);
            out.writeInt(clamp(task.uniformDelayTicks, 0, 72000));
            int count = Math.min(16, task.actions == null ? 0 : task.actions.size());
            out.writeByte(count);
            for (int i = 0; i < count; i++) {
                FakePlayerTask.TaskAction action = task.actions.get(i);
                out.writeUTF(safe(action == null ? "" : action.command, 160));
                out.writeInt(clamp(action == null ? 20 : action.delayTicks, 0, 72000));
            }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    private static FakePlayerTask decode(String payload) {
        try {
            byte[] raw = Base64.getUrlDecoder().decode(payload);
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(raw)))) {
                int version = in.readByte();
                if (version < 1 || version > 2) {
                    return null;
                }
                FakePlayerTask task = new FakePlayerTask();
                task.name = safe(in.readUTF(), 32);
                task.type = in.readByte() == 1 ? FakePlayerTask.Type.MULTI : FakePlayerTask.Type.SINGLE;
                task.botName = safe(in.readUTF(), 32);
                task.prefix = safe(in.readUTF(), 16);
                task.count = clamp(in.readInt(), 1, 64);
                task.repeatCount = clamp(in.readInt(), 0, 999);
                if (version >= 2) {
                    task.parallel = in.readBoolean();
                    task.uniformDelay = in.readBoolean();
                    task.uniformDelayTicks = clamp(in.readInt(), 0, 72000);
                }
                int count = Math.min(16, in.readUnsignedByte());
                for (int i = 0; i < count; i++) {
                    String command = safe(in.readUTF(), 160);
                    int delay = clamp(in.readInt(), 0, 72000);
                    if (!command.isBlank()) {
                        task.actions.add(new FakePlayerTask.TaskAction(command, delay));
                    }
                }
                return task;
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static String safe(String value, int max) {
        String text = value == null ? "" : value.replace("[", "").replace("]", "").trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class ComboEntry {
        final FakePlayerTaskCombo combo;
        final List<FakePlayerTask> tasks;

        ComboEntry(FakePlayerTaskCombo combo, List<FakePlayerTask> tasks) {
            this.combo = combo;
            this.tasks = tasks;
        }
    }

    static final class GroupEntry {
        final String name;
        final List<FakePlayerTask> tasks;
        final List<FakePlayerTaskCombo> combos;

        GroupEntry(String name, List<FakePlayerTask> tasks, List<FakePlayerTaskCombo> combos) {
            this.name = name;
            this.tasks = tasks;
            this.combos = combos;
        }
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
}
