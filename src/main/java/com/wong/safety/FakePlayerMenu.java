package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 客户端假人管理菜单。
 *
 * <p>只统计 /player 召唤出来的 bot_ 假人；真玩家不会进入菜单。
 * 服务端可能把“假人1”改名为 bot_1，因此这里通过 Tab 列表的新增条目
 * 反查真实名字，后续所有操作都使用真正的 bot_1。</p>
 */
final class FakePlayerMenu {
    private static final String PREFIX = "bot_";
    private static final String ZHENZHUR = "bot_zhenzhuR";
    private static final String ZHENZHUR_TAG = "服务器传送系统所需bot";
    private static final long PENDING_SPAWN_TIMEOUT_MS = 6_000L;

    /** 本次上线由本地 /player 召唤过的假人，key 为小写 Tab 名。 */
    private static final Map<String, String> OWNED = new LinkedHashMap<>();
    /** 真实 Tab 名 -> 玩家最初输入的召唤名。 */
    private static final Map<String, String> SPAWN_REQUEST = new LinkedHashMap<>();
    /** 已经见过的 Tab 假人，用来判断哪些是新召唤出来的。 */
    private static final Set<String> KNOWN_BOTS = new LinkedHashSet<>();
    /** 等待服务端改名/上线确认的召唤请求。 */
    private static final List<PendingSpawn> PENDING_SPAWNS = new ArrayList<>();

    /** 下线/停止/传送等指令队列，避免一次性刷出大量指令。 */
    private static final Deque<QueuedCommand> COMMAND_QUEUE = new ArrayDeque<>();
    private static int commandDelayTicks;
    private static boolean snapshotInitialized;

    private FakePlayerMenu() {
    }

    static String prefix() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        String prefix = config == null ? PREFIX : config.fakePlayerPrefix;
        return prefix == null ? "" : prefix.trim();
    }

    static boolean isBotName(String name) {
        if (name == null) {
            return false;
        }
        String prefix = prefix();
        // 空前缀表示管理/识别服务器上的所有玩家，不再限制 bot_。
        return prefix.isEmpty() || name.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    static void reset() {
        OWNED.clear();
        SPAWN_REQUEST.clear();
        KNOWN_BOTS.clear();
        PENDING_SPAWNS.clear();
        COMMAND_QUEUE.clear();
        commandDelayTicks = 0;
        snapshotInitialized = false;
    }

    /**
     * 记录一次本地召唤请求。真正的管理名要等 Tab 列表出现后确认。
     */
    static void expectSpawn(Minecraft client, String requestedName) {
        if (client == null || requestedName == null || requestedName.isBlank()) {
            return;
        }
        String requested = requestedName.trim();
        PENDING_SPAWNS.removeIf(pending -> pending.requested.equalsIgnoreCase(requested));
        PENDING_SPAWNS.add(new PendingSpawn(requested, System.currentTimeMillis()));
        if (PENDING_SPAWNS.size() > 16) {
            PENDING_SPAWNS.remove(0);
        }
    }

    /** 兼容旧调用：已知就是 bot_ 名字时直接记入我召唤的。 */
    static void recordSpawn(String name) {
        if (isBotName(name)) {
            OWNED.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            SPAWN_REQUEST.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            KNOWN_BOTS.add(name.toLowerCase(Locale.ROOT));
        }
    }

    /** 召唤成功后的短消息；即使安全提示被屏蔽或处于冷却，也会显示。 */
    static void sendSpawnSummary(Minecraft client, String actualName, String requestedName) {
        if (!isBotName(actualName) || client.player == null) {
            return;
        }

        String detail = actualName.equalsIgnoreCase(requestedName)
                ? actualName
                : requestedName + " → " + actualName;
        MutableComponent line = Component.literal("[假人管理] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("已召唤 " + detail + "（本次上线 " + OWNED.size() + " 个）。")
                        .withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(SafetyFakeplayerReminder.clickable("[管理假人]", ChatFormatting.AQUA,
                        "/staFakeplayer manage", "查看并下线在线假人"));
        SafetyFakeplayerReminder.sendReminder(client, line);
    }

    static void sendSpawnSummary(Minecraft client, String name) {
        sendSpawnSummary(client, name, name);
    }

    /** 当前 Tab 列表里所有 bot_ 开头的假人，按名字排序。 */
    static List<String> onlineBots(Minecraft client) {
        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            return List.of();
        }

        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (PlayerInfo info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (isBotName(name)) {
                names.add(name);
            }
        }
        return new ArrayList<>(names);
    }

    /** 打开图形化管理页面。 */
    static void showMenu(Minecraft client) {
        if (client.player == null || client.getConnection() == null) {
            return;
        }
        client.setScreenAndShow(new FakePlayerManagementScreen());
    }

    static boolean isOwned(String name) {
        return name != null && OWNED.containsKey(name.toLowerCase(Locale.ROOT));
    }

    /** 玩家最初输入的召唤名；服务端改名后仍能显示原始名字。 */
    static String requestedName(String actualName) {
        if (actualName == null) {
            return "";
        }
        return SPAWN_REQUEST.getOrDefault(actualName.toLowerCase(Locale.ROOT), actualName);
    }

    static boolean isZhenzhuOnline(Minecraft client) {
        return onlineBots(client).stream().anyMatch(ZHENZHUR::equalsIgnoreCase);
    }

    static boolean isOnline(Minecraft client, String name) {
        return name != null && onlineBots(client).stream().anyMatch(name::equalsIgnoreCase);
    }

    /** 是否已收藏；收藏列表本身决定顺序，bot_zhenzhuR 也可以被取消收藏。 */
    static boolean isFavorite(String name) {
        if (name == null) {
            return false;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        return config != null && config.favoriteBots != null
                && config.favoriteBots.contains(name.toLowerCase(Locale.ROOT));
    }

    /** 收藏/取消收藏；添加到末尾，不改变已有收藏的顺序。 */
    static void toggleFavorite(String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }
        if (config.favoriteBots == null) {
            config.favoriteBots = new ArrayList<>();
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (!config.favoriteBots.remove(key)) {
            config.favoriteBots.add(key);
        }
        config.save();
    }

    /** 只添加收藏，不切换；分享按钮使用，避免误取消已收藏的假人。 */
    static boolean removeFavorite(String name) {
        if (name == null) {
            return false;
        }
        boolean removed = SafetyFakeplayerReminder.CONFIG.favoriteBots.removeIf(
                existing -> existing != null && existing.equalsIgnoreCase(name));
        if (removed) {
            SafetyFakeplayerReminder.CONFIG.save();
        }
        return removed;
    }

    static boolean addFavorite(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return false;
        }
        if (config.favoriteBots == null) {
            config.favoriteBots = new ArrayList<>();
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (config.favoriteBots.contains(key)) {
            return false;
        }
        config.favoriteBots.add(key);
        config.save();
        return true;
    }

    /** 收藏列表（含离线），顺序就是配置中的收藏顺序；在线名字使用 Tab 实际大小写。 */
    static List<String> favorites(Minecraft client) {
        Map<String, String> display = new LinkedHashMap<>();
        for (String online : onlineBots(client)) {
            display.put(online.toLowerCase(Locale.ROOT), online);
        }
        List<String> result = new ArrayList<>();
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config != null && config.favoriteBots != null) {
            for (String name : config.favoriteBots) {
                if (name == null || name.isBlank()) {
                    continue;
                }
                String key = name.toLowerCase(Locale.ROOT);
                result.add(display.getOrDefault(key, name));
            }
        }
        return result;
    }

    /** 已知的全部假人：在线的、曾经上线过的、以及配置里出现过的离线假人。 */
    static List<String> knownBots(Minecraft client) {
        Map<String, String> names = new LinkedHashMap<>();
        for (String online : onlineBots(client)) {
            names.put(online.toLowerCase(Locale.ROOT), online);
        }
        for (Map.Entry<String, String> entry : OWNED.entrySet()) {
            names.putIfAbsent(entry.getKey(), entry.getValue());
        }
        for (String known : KNOWN_BOTS) {
            names.putIfAbsent(known, known);
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config != null) {
            if (config.favoriteBots != null) {
                for (String name : config.favoriteBots) {
                    addKnownName(names, name);
                }
            }
            if (config.botTags != null) {
                for (String name : config.botTags.keySet()) {
                    addKnownName(names, name);
                }
            }
            if (config.favoriteActions != null) {
                for (String name : config.favoriteActions.keySet()) {
                    addKnownName(names, name);
                }
            }
        }
        List<String> result = new ArrayList<>(names.values());
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    private static void addKnownName(Map<String, String> names, String name) {
        if (name != null && !name.isBlank()) {
            names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        }
    }

    /** 在收藏列表中上移/下移一位，返回是否发生变化。 */
    static boolean moveFavorite(String name, int delta) {
        if (name == null || delta == 0) {
            return false;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null || config.favoriteBots == null) {
            return false;
        }
        String key = name.toLowerCase(Locale.ROOT);
        int index = config.favoriteBots.indexOf(key);
        int target = index + delta;
        if (index < 0 || target < 0 || target >= config.favoriteBots.size()) {
            return false;
        }
        java.util.Collections.swap(config.favoriteBots, index, target);
        config.save();
        return true;
    }

    /** 某假人收藏的动作指令，按收藏顺序返回；不在配置中的返回空列表。 */
    static List<String> favoriteActions(String name) {
        if (name == null) {
            return List.of();
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null || config.favoriteActions == null) {
            return List.of();
        }
        List<String> actions = config.favoriteActions.get(name.toLowerCase(Locale.ROOT));
        return actions == null ? List.of() : List.copyOf(actions);
    }

    /** 收藏一个动作；同一假人重复收藏相同指令时返回 false。 */
    static boolean addFavoriteAction(String name, String command) {
        if (name == null || name.isBlank() || command == null || command.isBlank()) {
            return false;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return false;
        }
        if (config.favoriteActions == null) {
            config.favoriteActions = new LinkedHashMap<>();
        }
        String commandText = command.trim();
        if (commandText.startsWith("/")) {
            commandText = commandText.substring(1).trim();
        }
        if (commandText.isEmpty()) {
            return false;
        }
        List<String> actions = config.favoriteActions.computeIfAbsent(
                name.toLowerCase(Locale.ROOT), key -> new ArrayList<>());
        final String candidate = commandText;
        if (actions.stream().anyMatch(existing -> existing.equalsIgnoreCase(candidate))) {
            return false;
        }
        if (actions.size() >= 8) {
            return false;
        }
        actions.add(commandText);
        config.save();
        return true;
    }

    /** 用给定动作替换某假人的全部收藏动作；空列表表示清空。 */
    static void replaceFavoriteActions(String name, List<String> commands) {
        if (name == null || name.isBlank()) {
            return;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (config.favoriteActions == null) {
            config.favoriteActions = new LinkedHashMap<>();
        }
        config.favoriteActions.remove(key);
        if (commands != null) {
            for (String raw : commands) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String command = raw.trim();
                if (command.startsWith("/")) {
                    command = command.substring(1).trim();
                }
                if (command.isEmpty()) {
                    continue;
                }
                List<String> actions = config.favoriteActions.computeIfAbsent(
                        key, ignored -> new ArrayList<>());
                if (actions.size() >= 8) {
                    break;
                }
                final String candidate = command;
                boolean exists = actions.stream().anyMatch(old -> old.equalsIgnoreCase(candidate));
                if (!exists) {
                    actions.add(command);
                }
            }
        }
        if (config.favoriteActions.containsKey(key)
                && config.favoriteActions.get(key).isEmpty()) {
            config.favoriteActions.remove(key);
        }
        config.save();
    }

    /** 删除某假人的第 index 个收藏动作。 */
    static boolean removeFavoriteAction(String name, int index) {
        if (name == null || name.isBlank()) {
            return false;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null || config.favoriteActions == null) {
            return false;
        }
        String key = name.toLowerCase(Locale.ROOT);
        List<String> actions = config.favoriteActions.get(key);
        if (actions == null || index < 0 || index >= actions.size()) {
            return false;
        }
        actions.remove(index);
        if (actions.isEmpty()) {
            config.favoriteActions.remove(key);
        }
        config.save();
        return true;
    }

    /** 执行收藏动作；指令必须已经包含 player 与假人名。 */
    static void executeFavoriteAction(Minecraft client, String name, String command) {
        if (client.player == null || client.getConnection() == null
                || name == null || command == null || command.isBlank()) {
            return;
        }
        String text = command.trim();
        if (text.startsWith("/")) {
            text = text.substring(1).trim();
        }
        if (text.isEmpty()) {
            return;
        }
        client.player.connection.sendCommand(text);
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[假人管理] 已执行收藏动作：" + text).withStyle(ChatFormatting.GRAY));
    }

    static void spawnZhenzhuR(Minecraft client) {
        spawn(client, ZHENZHUR);
    }

    /** 在玩家当前位置上线一个指定假人（Carpet 默认使用指令来源位置）。 */
    static void spawn(Minecraft client, String name) {
        if (client.player == null || client.getConnection() == null || !isBotName(name)) {
            return;
        }
        expectSpawn(client, name);
        client.player.connection.sendCommand("player " + name + " spawn");
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[假人管理] 正在召唤 " + name + "。")
                        .withStyle(ChatFormatting.YELLOW));
    }

    /** 客户端标注；zhenzhuR 没被改过时返回默认说明。 */
    static String tagOf(String name) {
        if (name == null) {
            return "";
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        String key = name.toLowerCase(Locale.ROOT);
        if (config != null && config.botTags != null && config.botTags.containsKey(key)) {
            return config.botTags.get(key);
        }
        return ZHENZHUR.equalsIgnoreCase(name) ? ZHENZHUR_TAG : "";
    }

    static void setTag(String name, String tag) {
        if (name == null || name.isBlank()) {
            return;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }
        if (config.botTags == null) {
            config.botTags = new LinkedHashMap<>();
        }
        String key = name.toLowerCase(Locale.ROOT);
        String value = tag == null ? "" : tag.trim();
        if (value.isEmpty()) {
            // 空字符串表示“明确清除”，不再回退到 zhenzhuR 默认标注。
            config.botTags.put(key, "");
        } else {
            config.botTags.put(key, value.length() > 64 ? value.substring(0, 64) : value);
        }
        config.save();
    }

    /** 把所有在线 bot_ 假人排入下线队列。 */
    static void killAll(Minecraft client) {
        queueKill(client, onlineBots(client));
    }

    /**
     * 召唤到身边：在线先 kill，留出服务端清理时间，再 spawn。
     * Carpet 的 spawn 默认使用指令来源（也就是玩家）的位置和维度。
     */
    static void summonToSelf(Minecraft client, String name) {
        if (name == null) {
            return;
        }
        queueSummon(client, List.of(name));
    }

    /** 按顺序排队召唤多个假人，避免每次 enqueueScheduled 清空上一条。 */
    static void queueSummon(Minecraft client, Collection<String> names) {
        if (client.player == null || client.getConnection() == null || names == null) {
            return;
        }
        List<QueuedCommand> commands = new ArrayList<>();
        int count = 0;
        for (String raw : names) {
            if (raw == null) {
                continue;
            }
            String name = raw.trim();
            if (name.isEmpty() || !isBotName(name)) {
                continue;
            }
            expectSpawn(client, name);
            if (isOnline(client, name)) {
                commands.add(new QueuedCommand("player " + name + " kill", 20));
            }
            commands.add(new QueuedCommand("player " + name + " spawn", 0));
            count++;
        }
        if (count == 0) {
            return;
        }
        enqueueScheduled(client, commands, "依次召唤 " + count + " 个假人");
    }

    /** 把指定假人排入下线队列，供管理页面批量操作。 */
    static void queueKill(Minecraft client, Collection<String> names) {
        queueCommands(client, names, "kill", "下线");
    }

    static void queueStop(Minecraft client, Collection<String> names) {
        queueCommands(client, names, "stop", "停止动作");
    }

    static void queueTeleport(Minecraft client, Collection<String> names) {
        if (client.player == null || client.getConnection() == null) {
            return;
        }
        String self = client.player.getName().getString();
        List<String> commands = new ArrayList<>();
        for (String name : names) {
            if (isBotName(name)) {
                commands.add("tp " + name + " " + self);
            }
        }
        enqueue(client, commands, "传送到身边");
    }

    private static void queueCommands(Minecraft client, Collection<String> names,
                                      String action, String label) {
        List<String> commands = new ArrayList<>();
        if (names != null) {
            for (String name : names) {
                if (isBotName(name)) {
                    commands.add("player " + name + " " + action);
                }
            }
        }
        enqueue(client, commands, label);
    }

    private static void enqueue(Minecraft client, List<String> commands, String label) {
        if (client.player == null || client.getConnection() == null || commands.isEmpty()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[假人管理] 没有可执行的对象。").withStyle(ChatFormatting.GRAY));
            return;
        }
        COMMAND_QUEUE.clear();
        for (String command : commands) {
            COMMAND_QUEUE.add(new QueuedCommand(command, 2));
        }
        commandDelayTicks = 0;
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[假人管理] 已排队" + label + " " + commands.size() + " 个假人。")
                        .withStyle(ChatFormatting.YELLOW));
    }

    static void tick(Minecraft client) {
        if (client.player == null || client.getConnection() == null) {
            return;
        }
        detectSpawnedBots(client);

        if (COMMAND_QUEUE.isEmpty()) {
            return;
        }
        if (commandDelayTicks > 0) {
            commandDelayTicks--;
            return;
        }

        QueuedCommand queued = COMMAND_QUEUE.poll();
        if (queued != null) {
            String command = queued.command == null ? "" : queued.command.strip();
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            if (!command.isEmpty()) {
                client.player.connection.sendCommand(command);
            }
            commandDelayTicks = queued.waitAfter;
        }
        if (COMMAND_QUEUE.isEmpty()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[假人管理] 操作指令已全部发送。")
                            .withStyle(ChatFormatting.GREEN));
        }
    }

    /**
     * 把服务端新出现的 bot_ 与本地召唤请求配对。
     *
     * <p>例如输入“假人1”，服务端实际生成 {@code bot_1}；这里根据
     * 规范化名字或 FIFO 顺序认领新条目，管理页面随后只操作 bot_1。</p>
     */
    private static void detectSpawnedBots(Minecraft client) {
        List<String> current = onlineBots(client);
        Set<String> currentKeys = new LinkedHashSet<>();
        for (String name : current) {
            currentKeys.add(name.toLowerCase(Locale.ROOT));
        }

        if (!snapshotInitialized) {
            KNOWN_BOTS.addAll(currentKeys);
            snapshotInitialized = true;
            return;
        }

        List<String> newBots = new ArrayList<>();
        for (String name : current) {
            if (!KNOWN_BOTS.contains(name.toLowerCase(Locale.ROOT))) {
                newBots.add(name);
            }
        }
        KNOWN_BOTS.addAll(currentKeys);

        long now = System.currentTimeMillis();
        PENDING_SPAWNS.removeIf(pending -> now - pending.at > PENDING_SPAWN_TIMEOUT_MS);

        for (String actual : newBots) {
            PendingSpawn match = takeMatchingPending(actual);
            if (match == null) {
                continue;
            }
            String key = actual.toLowerCase(Locale.ROOT);
            OWNED.put(key, actual);
            SPAWN_REQUEST.put(key, match.requested);
            sendSpawnSummary(client, actual, match.requested);
        }
    }

    private static PendingSpawn takeMatchingPending(String actual) {
        String expected = normalizeRequested(actual);
        for (int i = 0; i < PENDING_SPAWNS.size(); i++) {
            PendingSpawn pending = PENDING_SPAWNS.get(i);
            String normalized = normalizeRequested(pending.requested);
            if (normalized != null && normalized.equalsIgnoreCase(expected)) {
                PENDING_SPAWNS.remove(i);
                return pending;
            }
        }
        if (!PENDING_SPAWNS.isEmpty()) {
            return PENDING_SPAWNS.remove(0);
        }
        return null;
    }

    /** “假人1” -> “bot_1”；已经带 bot_ 前缀时不再重复添加。 */
    private static String normalizeRequested(String name) {
        if (name == null) {
            return null;
        }
        String ascii = name.replaceAll("[^A-Za-z0-9_]", "");
        if (ascii.isEmpty()) {
            return null;
        }
        String prefix = prefix();
        if (prefix.isEmpty() || ascii.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return ascii;
        }
        return prefix + ascii;
    }

    private static void enqueueScheduled(Minecraft client, List<QueuedCommand> commands, String label) {
        if (client.player == null || client.getConnection() == null || commands.isEmpty()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[假人管理] 没有可执行的对象。").withStyle(ChatFormatting.GRAY));
            return;
        }
        COMMAND_QUEUE.clear();
        COMMAND_QUEUE.addAll(commands);
        commandDelayTicks = 0;
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[假人管理] 已排队" + label + "。").withStyle(ChatFormatting.YELLOW));
    }

    private record PendingSpawn(String requested, long at) {
    }

    private record QueuedCommand(String command, int waitAfter) {
    }
}
