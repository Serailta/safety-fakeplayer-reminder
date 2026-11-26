package com.wong.safety;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 客户端侧的假人使用安全提醒。
 *
 * <p>本模组不依赖服务端安装本模组：它监听本地客户端发出的
 * {@code /player <名字> spawn|kill} 指令，并结合客户端收到的
 * 原版服务器时间包显示时间。唯一的小 Mixin 只读取 Tab 页脚。</p>
 */
public class SafetyFakeplayerReminder implements ClientModInitializer {
    public static final String MOD_ID = "safety-fakeplayer-reminder";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final Pattern PLAYER_COMMAND = Pattern.compile(
            "^/?player\\s+(\\S+)\\s+(spawn|kill)(?:\\s.*)?$",
            Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter REAL_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static SafetyConfig CONFIG;

    private static KeyMapping configKey;
    private static KeyMapping fakePlayerMenuKey;
    private static long joinedAt;
    private static boolean loginMessagePending;
    private static long lastSundayReminderAt;
    private static LocalDate lastSundayDate;
    private static boolean sundayOverride;

    /** 同一个假人（名字小写）上一次召唤提示时间。 */
    private static final Map<String, Long> LAST_SPAWN_TIP_AT = new HashMap<>();

    /**
     * 同一个假人（名字小写）上一次退出致谢时间。
     *
     * <p>必须和召唤提示分开计时：假人刚召唤出来就被 kill 时，
     * 召唤提示不应把退出致谢一起冷却掉。</p>
     */
    private static final Map<String, Long> LAST_KILL_THANKS_AT = new HashMap<>();

    /** 最近连续召唤的假人名字 -> 时间，用于脚本行为检测。 */
    private static final Map<String, Long> RECENT_SPAWNS = new LinkedHashMap<>();

    /** 每个系列上次弹脚本提示的时间，避免反复询问。 */
    private static final Map<String, Long> LAST_SCRIPT_PROMPT_AT = new HashMap<>();

    /** 用户点了“忽略”的系列，本次游戏会话不再询问。 */
    private static final Set<String> IGNORED_SCRIPT_PREFIXES = new HashSet<>();

    @Override
    public void onInitializeClient() {
        CONFIG = SafetyConfig.load();
        // 可选：把 STAHelp 配置页挂到 MaLiLib 的配置切换器里。
        MaLiLibIntegration.init();
        ServuxWorldtest.register();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            resetSessionState();
            TpsMonitor.reset();
            QuestionResponder.reset();
            ServuxWorldtest.reset();
            joinedAt = System.currentTimeMillis();
            loginMessagePending = true;
            lastSundayReminderAt = 0L;
            lastSundayDate = null;
            sundayOverride = false;
            FakePlayerTaskManager.resumeOnJoin(client);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            loginMessagePending = false;
            lastSundayReminderAt = 0L;
            lastSundayDate = null;
            sundayOverride = false;
            FakePlayerTaskManager.suspend(client);
            resetSessionState();
            TpsMonitor.reset();
            QuestionResponder.reset();
            ServuxWorldtest.reset();
        });

        // 注册真正的客户端指令，获得补全和正确的本地执行路径。
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                ClientCommandHandler.register(dispatcher));
        // 在指令真正发出前读取本地 /player 指令；返回 true 表示不拦截。
        // 这样即使服务端拒绝指令，客户端也能稳定给出提示。
        ClientSendMessageEvents.ALLOW_COMMAND.register(SafetyFakeplayerReminder::onAllowCommand);
        ClientSendMessageEvents.CHAT.register(QuestionResponder::onLocalChat);
        ShareChatHandler.register();
        TaskShareHandler.register();
        // Carpet 的 /log mobcaps 同时会把紧凑统计发到系统聊天；不能只依赖 Tab 页脚。
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> TpsMonitor.acceptChat(message));
        ClientTickEvents.END_CLIENT_TICK.register(SafetyFakeplayerReminder::onEndTick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "task_hud"),
                (extractor, deltaTracker) -> FakePlayerTaskHud.render(extractor));

        // 默认不占用任何快捷键；需要时让玩家自己去“按键设置”里绑定。
        configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".open_config",
                InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(),
                KeyMapping.Category.MISC));
        fakePlayerMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".open_fakeplayer_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(),
                KeyMapping.Category.MISC));

        PerformanceSnapshot.prewarmHardware();
        LOGGER.info("{} loaded; config={}", MOD_ID, CONFIG.restartTime);
    }

    private static void resetSessionState() {
        FakePlayerMenu.reset();
        FakePlayerTaskManager.reset();
        NetworkHistory.reset();
        PerformanceTest.abort();
        // 保留最近一次性能测试的 FPS 曲线，直到玩家重新测试或退出游戏。
        TaskShareHandler.reset();
        ShareChatHandler.reset();
        LAST_SPAWN_TIP_AT.clear();
        LAST_KILL_THANKS_AT.clear();
        RECENT_SPAWNS.clear();
        LAST_SCRIPT_PROMPT_AT.clear();
        IGNORED_SCRIPT_PREFIXES.clear();
    }

    private static void onEndTick(Minecraft client) {
        // 允许在标题画面打开设置（如果玩家自行绑定了快捷键）。
        while (configKey != null && configKey.consumeClick()) {
            openConfig(client);
        }
        while (fakePlayerMenuKey != null && fakePlayerMenuKey.consumeClick()) {
            if (client.player != null && client.getConnection() != null) {
                FakePlayerMenu.showMenu(client);
            }
        }

        if (client.player == null || client.level == null) {
            return;
        }

        // JOIN 事件触发时 player 偶尔尚未就绪；每 tick 兜底恢复一次断点。
        FakePlayerTaskManager.resumeOnJoin(client);
        TpsMonitor.tick(client);
        NetworkHistory.tick(client);
        FpsHistory.tick(client);
        PerformanceTest.tick(client);
        ServuxWorldtest.tick(client);
        FakePlayerMenu.tick(client);
        FakePlayerTaskManager.tick(client);
        TaskShareHandler.tick(client);
        ShareChatHandler.tick(client);
        long now = System.currentTimeMillis();

        if (loginMessagePending && now - joinedAt >= 1500L) {
            loginMessagePending = false;
            boolean sunday = isSunday();

            if (CONFIG.loginTimeInfo) {
                sendLoginInfo(client, sunday);
            }

            if (sunday && CONFIG.sundayReminder) {
                // 登录信息里已经带上了周日提醒，避免同一时刻重复发两遍。
                if (!CONFIG.loginTimeInfo) {
                    sendSundayReminder(client);
                }
                lastSundayDate = LocalDate.now();
                lastSundayReminderAt = now;
            } else {
                // 如果周六登录，把日期留空；跨到周日 00:00 时立即补一次提醒。
                lastSundayDate = null;
                lastSundayReminderAt = now;
            }
        }

        if (CONFIG.sundayReminder && isSunday()) {
            long interval = CONFIG.sundayReminderIntervalMinutes * 60_000L;
            LocalDate today = LocalDate.now();
            boolean enteredSunday = !sundayOverride
                    && (lastSundayDate == null || !lastSundayDate.equals(today));

            if (enteredSunday) {
                sendSundayReminder(client);
                lastSundayDate = today;
                lastSundayReminderAt = now;
            } else if (lastSundayReminderAt <= 0L) {
                lastSundayReminderAt = now;
            } else if (now - lastSundayReminderAt >= interval) {
                sendSundayReminder(client);
                lastSundayReminderAt = now;
            }
        }
    }

    private static boolean onAllowCommand(String command) {
        if (FakePlayerTaskManager.isSuppressingFeedback()) {
            return true;
        }
        onPlayerCommand(command);
        return true;
    }

    private static void onPlayerCommand(String command) {
        if (command == null || CONFIG == null) {
            return;
        }

        Matcher matcher = PLAYER_COMMAND.matcher(command.trim());
        if (!matcher.matches()) {
            return;
        }

        String fakePlayerName = matcher.group(1);
        String action = matcher.group(2).toLowerCase(Locale.ROOT);
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if ("spawn".equals(action)) {
            handleSpawn(client, fakePlayerName, now);
        } else {
            handleKill(client, fakePlayerName, now);
        }
    }

    private static void handleSpawn(Minecraft client, String name, long now) {
        // 管理菜单独立于安全提示：服务端可能把“假人1”改名成 bot_1，
        // 先把这次召唤挂起，等 Tab 列表出现真实 bot_ 名字后再认领。
        FakePlayerMenu.expectSpawn(client, name);

        // 屏蔽组里的假人不应再产生任何安全提示，也不参与脚本询问。
        if (isMuted(name)) {
            return;
        }

        TpsMonitor.checkOnSpawn(client);

        if (CONFIG.scriptDetection) {
            trackSpawn(client, name, now);
        }

        if (!CONFIG.spawnTip) {
            return;
        }
        if (!allowReminder(LAST_SPAWN_TIP_AT, name, now)) {
            return;
        }

        sendReminder(client, Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("已召唤假人 " + name + "。")
                        .withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("请规范使用假人，注意加载范围，保护机器，安全生产！")
                        .withStyle(ChatFormatting.YELLOW)));
    }

    private static void handleKill(Minecraft client, String name, long now) {
        if (isMuted(name) || !CONFIG.killThanks) {
            return;
        }
        if (!allowReminder(LAST_KILL_THANKS_AT, name, now)) {
            return;
        }

        sendReminder(client, Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("已移除假人 " + name + "。")
                        .withStyle(ChatFormatting.GRAY))
                .append(Component.literal("感谢您为生产安全做出的贡献")
                        .withStyle(ChatFormatting.GREEN)));
    }

    /**
     * 同一个假人的同类提示使用独立冷却；不同名字各自计时。
     *
     * <p>召唤提示与退出致谢分别使用不同 Map，因此刚召唤的假人
     * 立刻被 kill 时仍会收到感谢。</p>
     */
    private static boolean allowReminder(Map<String, Long> timestamps, String name, long now) {
        String key = name.toLowerCase(Locale.ROOT);
        long cooldown = CONFIG.fakePlayerCooldownMinutes * 60_000L;
        long last = timestamps.getOrDefault(key, 0L);
        if (now < last) {
            // 系统时间被往回调时，不要让冷却永久卡住。
            last = 0L;
        }
        if (now - last < cooldown) {
            return false;
        }
        timestamps.put(key, now);
        return true;
    }

    private static void trackSpawn(Minecraft client, String name, long now) {
        long window = Math.max(10L, CONFIG.scriptBurstWindowSeconds) * 1000L;
        RECENT_SPAWNS.entrySet().removeIf(entry -> now - entry.getValue() > window);
        RECENT_SPAWNS.put(name, now);

        if (RECENT_SPAWNS.size() < CONFIG.scriptBurstCount) {
            return;
        }

        String prefix = seriesPrefix(RECENT_SPAWNS.keySet());
        if (prefix == null || isMuted(prefix) || IGNORED_SCRIPT_PREFIXES.contains(prefix)) {
            return;
        }

        long promptCooldown = CONFIG.scriptPromptCooldownMinutes * 60_000L;
        long lastPrompt = LAST_SCRIPT_PROMPT_AT.getOrDefault(prefix, 0L);
        if (now < lastPrompt) {
            LAST_SCRIPT_PROMPT_AT.put(prefix, 0L);
            lastPrompt = 0L;
        }
        if (now - lastPrompt < promptCooldown) {
            return;
        }
        LAST_SCRIPT_PROMPT_AT.put(prefix, now);
        sendScriptPrompt(client, prefix, RECENT_SPAWNS.size());
    }

    /**
     * 取一组名字的最长公共前缀，再去掉末尾数字。
     * 例如 bot_01 / bot_02 -> bot_，farm1 / farm2 -> farm。
     */
    private static String seriesPrefix(Collection<String> names) {
        if (names.size() < 2) {
            return null;
        }
        String prefix = null;
        for (String name : names) {
            if (prefix == null) {
                prefix = name;
                continue;
            }
            while (!prefix.isEmpty() && !name.startsWith(prefix)) {
                prefix = prefix.substring(0, prefix.length() - 1);
            }
            if (prefix.isEmpty()) {
                return null;
            }
        }
        prefix = prefix.replaceAll("\\d+$", "");
        return prefix.length() >= 3 ? prefix : null;
    }

    private static void sendScriptPrompt(Minecraft client, String prefix, int count) {
        sendReminder(client, Component.literal("[假人安全提醒] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("检测到连续召唤 " + count + " 个假人（"
                                + prefix + "*）。")
                        .withStyle(ChatFormatting.YELLOW)));
        sendReminder(client, Component.literal("您似乎在执行脚本任务，是否将该系列假人名称加入提示屏蔽组。")
                .withStyle(ChatFormatting.YELLOW));

        Component actions = clickable("[加入屏蔽组]", ChatFormatting.GREEN,
                "/staFakeplayer mute " + prefix,
                "以后 " + prefix + "* 不再提示")
                .append(Component.literal("    ").withStyle(ChatFormatting.DARK_GRAY))
                .append(clickable("[忽略]", ChatFormatting.GRAY,
                        "/staFakeplayer ignore " + prefix,
                        "本次游戏不再询问这个系列"));
        sendReminder(client, actions);
    }

    static MutableComponent clickable(String text, ChatFormatting color, String command, String hover) {
        return Component.literal(text).withStyle(Style.EMPTY
                .withColor(color)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private static void sendLoginInfo(Minecraft client, boolean sunday) {
        sendReminder(client, Component.literal("===== 假人安全提醒 =====").withStyle(ChatFormatting.GOLD));

        long ticks = client.level.getOverworldClockTime();
        long day = Math.floorDiv(ticks, 24000L);
        long timeOfDay = Math.floorMod(ticks, 24000L);
        int hour = (int) ((timeOfDay / 1000L + 6L) % 24L);
        int minute = (int) ((timeOfDay % 1000L) * 60L / 1000L);
        String serverClock = String.format("%02d:%02d", hour, minute);

        sendReminder(client, Component.literal("服务器时间：第 " + (day + 1L) + " 天 " + serverClock)
                .withStyle(ChatFormatting.WHITE)
                .append(Component.literal("（服务器时间包）").withStyle(ChatFormatting.DARK_GRAY)));

        ZonedDateTime realTime = ZonedDateTime.now();
        sendReminder(client, Component.literal("现实时间：" + realTime.format(REAL_TIME_FORMAT)
                        + "（" + ZoneId.systemDefault() + "）")
                .withStyle(ChatFormatting.GRAY));

        if (sunday && CONFIG.sundayReminder) {
            sendReminder(client, sundayLine());
        }

        sendReminder(client, Component.literal("提示：/staFakeplayer help 查看指令；设置快捷键默认未绑定。")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    static void sendSundayReminder(Minecraft client) {
        sendReminder(client, Component.literal("[安全提醒] ").withStyle(ChatFormatting.GOLD)
                .append(sundayLine()));
    }

    static Component sundayLine() {
        return Component.literal("今天是周日，有服务器重启任务：服务器重启在周一 "
                        + CONFIG.restartTime + "。")
                .withStyle(ChatFormatting.YELLOW);
    }

    static void sendChat(Minecraft client, Component component) {
        if (client.gui != null) {
            // 第二个参数 false = 普通聊天栏；true 会变成 actionbar。
            client.gui.chatListener().handleSystemMessage(component, false);
        }
    }

    /** 安全/性能/上线汇总等提示：任务运行期间全部改由 HUD 呈现。 */
    static void sendReminder(Minecraft client, Component component) {
        if (FakePlayerTaskManager.hasActive()) {
            return;
        }
        sendChat(client, component);
    }

    static boolean isSunday() {
        return sundayOverride || ZonedDateTime.now().getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    static boolean isSundayOverride() {
        return sundayOverride;
    }

    static void toggleSundayOverride() {
        sundayOverride = !sundayOverride;
        lastSundayReminderAt = System.currentTimeMillis();
        // 开启模拟时先记下“今天”，立刻提醒一次后按间隔重复；
        // 关闭模拟时若正好是真实周日，也按间隔继续，而不是马上再发一次。
        lastSundayDate = (sundayOverride || ZonedDateTime.now().getDayOfWeek() == DayOfWeek.SUNDAY)
                ? LocalDate.now() : null;
    }

    static void openConfig(Minecraft client) {
        if (client == null) {
            return;
        }
        // 指令执行时聊天界面尚未关闭；延后到下一 tick，避免 setScreen 被 ChatScreen 覆盖。
        client.execute(() -> {
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cloth-config")) {
                client.setScreenAndShow(ClothConfigScreen.create(null));
            } else {
                client.setScreenAndShow(new SafetyConfigScreen(null));
            }
        });
    }

    static InputConstants.Key getConfigKey() {
        return mappingKey(configKey);
    }

    static InputConstants.Key getFakePlayerMenuKey() {
        return mappingKey(fakePlayerMenuKey);
    }

    private static InputConstants.Key mappingKey(KeyMapping mapping) {
        if (mapping == null) {
            return InputConstants.UNKNOWN;
        }
        // KeyMapping 没有公开的 getKey()；saveString() 返回 key.keyboard.xxx，
        // 再交给 InputConstants 解析，避免反射在正式环境被混淆名影响。
        try {
            InputConstants.Key key = InputConstants.getKey(mapping.saveString());
            return key == null ? InputConstants.UNKNOWN : key;
        } catch (RuntimeException e) {
            return InputConstants.UNKNOWN;
        }
    }

    static void setConfigKey(InputConstants.Key key) {
        if (configKey != null && key != null) {
            configKey.setKey(key);
        }
    }

    static void setFakePlayerMenuKey(InputConstants.Key key) {
        if (fakePlayerMenuKey != null && key != null) {
            fakePlayerMenuKey.setKey(key);
        }
    }

    static void reloadConfig() {
        CONFIG = SafetyConfig.load();
        MaLiLibIntegration.reloadHotkeys();
        LAST_SPAWN_TIP_AT.clear();
        LAST_KILL_THANKS_AT.clear();
        RECENT_SPAWNS.clear();
        LAST_SCRIPT_PROMPT_AT.clear();
        IGNORED_SCRIPT_PREFIXES.clear();
    }

    static boolean isMuted(String name) {
        if (name == null || name.isEmpty() || CONFIG == null || CONFIG.mutedGroups == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String group : CONFIG.mutedGroups) {
            if (group == null || group.isEmpty()) {
                continue;
            }
            if (lower.startsWith(group.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    static boolean muteGroup(String rawPrefix) {
        String prefix = cleanGroup(rawPrefix);
        if (prefix.isEmpty()) {
            return false;
        }
        if (isMuted(prefix)) {
            return false;
        }
        CONFIG.mutedGroups.add(prefix);
        CONFIG.save();
        IGNORED_SCRIPT_PREFIXES.remove(prefix);
        LAST_SCRIPT_PROMPT_AT.remove(prefix);
        return true;
    }

    static boolean unmuteGroup(String rawPrefix) {
        String prefix = cleanGroup(rawPrefix);
        if (prefix.isEmpty()) {
            return false;
        }
        boolean removed = CONFIG.mutedGroups.removeIf(group ->
                group != null && group.equalsIgnoreCase(prefix));
        if (removed) {
            CONFIG.save();
        }
        return removed;
    }

    static void clearMutedGroups() {
        if (CONFIG.mutedGroups != null && !CONFIG.mutedGroups.isEmpty()) {
            CONFIG.mutedGroups.clear();
            CONFIG.save();
        }
    }

    static void ignoreScriptPrefix(String rawPrefix) {
        String prefix = cleanGroup(rawPrefix);
        if (!prefix.isEmpty()) {
            IGNORED_SCRIPT_PREFIXES.add(prefix);
        }
    }

    static List<String> mutedGroups() {
        if (CONFIG == null || CONFIG.mutedGroups == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(CONFIG.mutedGroups);
    }

    private static String cleanGroup(String value) {
        if (value == null) {
            return "";
        }
        String prefix = value.trim();
        if (prefix.endsWith("*")) {
            prefix = prefix.substring(0, prefix.length() - 1).trim();
        }
        return prefix;
    }
}
