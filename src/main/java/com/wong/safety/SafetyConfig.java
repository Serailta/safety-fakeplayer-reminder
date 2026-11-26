package com.wong.safety;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 所有可调项都保存在 config/safety-fakeplayer-reminder.json。
 *
 * <p>这是纯客户端配置，不会向服务器发送任何额外数据。</p>
 */
public final class SafetyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /** 配置结构版本，用于给旧配置文件补上新增开关。 */
    public int configVersion = 5;

    /** 登录后是否在聊天栏显示服务器时间/现实时间。 */
    public boolean loginTimeInfo = true;

    /** /player &lt;name&gt; spawn 时是否提示。 */
    public boolean spawnTip = true;

    /** /player &lt;name&gt; kill 时是否致谢。 */
    public boolean killThanks = true;

    /**
     * 同一个假人的提醒冷却，单位分钟。
     *
     * <p>spawn 与 kill 共用同一个计时器：同一个名字 5 分钟内只提醒一次，
     * 不同名字各自重新计时。</p>
     */
    public int fakePlayerCooldownMinutes = 5;

    /** 周日是否提示重启任务，并在在线期间周期性重复。 */
    public boolean sundayReminder = true;

    /** 周日提醒的在线重复间隔，单位分钟。 */
    public int sundayReminderIntervalMinutes = 60;

    /** 重启时间（周一），HH:mm。 */
    public String restartTime = "06:05";

    /** 是否检测“连续召唤多个假人”的脚本行为。 */
    public boolean scriptDetection = true;

    /** 连续召唤达到多少个不同假人后询问是否加入屏蔽组。 */
    public int scriptBurstCount = 3;

    /** 连续召唤的统计窗口，单位秒。 */
    public int scriptBurstWindowSeconds = 90;

    /** 同一个系列两次询问之间的最短间隔，单位分钟。 */
    public int scriptPromptCooldownMinutes = 10;

    /** 屏蔽组前缀；名字以其中任意一项开头的假人不再提示。 */
    public List<String> mutedGroups = new ArrayList<>();

    /** 召唤假人时是否读取 Carpet 的 /log tps HUD 并检查性能。 */
    public boolean tpsCheck = true;

    /** TPS 低于该值时告警。 */
    public double tpsThreshold = 19.5;

    /** MSPT 高于该值时告警。 */
    public double msptThreshold = 50.0;

    /** 本地玩家只发送问号时，是否自动接一句话。 */
    public boolean questionReply = true;

    /** 两次问号自动回复之间的最短间隔，单位秒。 */
    public int questionReplyCooldownSeconds = 10;

    /** 客户端假人标注：key 为小写 Tab 名字，value 为备注文字。 */
    public Map<String, String> botTags = new LinkedHashMap<>();

    /** 每个假人的收藏动作：key 为小写 Tab 名字，value 为按收藏顺序保存的指令。 */
    public Map<String, List<String>> favoriteActions = new LinkedHashMap<>();

    /** 收藏的假人（小写 Tab 名字，按显示顺序保存）；收藏卡片固定显示，离线也不消失。 */
    public List<String> favoriteBots = new ArrayList<>(List.of("bot_zhenzhuR"));

    /** 识别假人的前缀；默认 bot_，留空表示把服务器上所有玩家都当作可管理对象。 */
    public String fakePlayerPrefix = "bot_";

    /** MaLiLib 组合快捷键：打开设置；空字符串表示不绑定。 */
    public String comboConfigShortcut = "";

    /** MaLiLib 组合快捷键：打开假人管理；默认 X+Z（MaLiLib 存储为 X,Z）。 */
    public String comboMenuShortcut = "X,Z";

    /** 假人任务。 */
    public List<FakePlayerTask> fakePlayerTasks = new ArrayList<>();

    /** 假人任务组（只做组织容器，任务仍保存在 fakePlayerTasks 中）。 */
    public List<FakePlayerTaskGroup> taskGroups = new ArrayList<>();

    /** 假人任务组合：把多个任务按顺序串起来，并支持组合循环。 */
    public List<FakePlayerTaskCombo> taskCombos = new ArrayList<>();

    /** 退出服务器时暂停的任务组合快照。 */
    public FakePlayerTaskCombo comboResume;
    public int comboResumeTaskIndex;
    public int comboResumeCycleIndex;
    public int comboResumeWaitTicks;

    /** 退出服务器时暂停的任务快照；下次登录自动从断点继续。 */
    public FakePlayerTask taskResume;
    public int taskResumeBotIndex;
    public int taskResumeActionIndex;
    public int taskResumePassIndex = 1;
    public int taskResumePassesRemaining;
    public int taskResumeWaitTicks;

    public static SafetyConfig load() {
        Path path = configPath();
        if (!Files.isRegularFile(path)) {
            SafetyConfig defaults = new SafetyConfig();
            defaults.save();
            return defaults;
        }

        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            SafetyConfig loaded = GSON.fromJson(json, SafetyConfig.class);
            if (loaded == null) {
                loaded = new SafetyConfig();
            }
            if (loaded.configVersion < 2) {
                // 旧版本没有这两个开关；补成默认开启，而不是被 Gson 的 false 默认值关掉。
                loaded.tpsCheck = true;
                loaded.questionReply = true;
                loaded.configVersion = 2;
            }
            if (loaded.configVersion < 3) {
                // 旧版本的空收藏列表不是“用户主动取消”，迁移时补上默认的 zhenzhuR。
                if (loaded.favoriteBots == null || loaded.favoriteBots.isEmpty()) {
                    loaded.favoriteBots = new ArrayList<>(List.of("bot_zhenzhuR"));
                }
                loaded.configVersion = 3;
            }
            if (loaded.configVersion < 4) {
                // 新版默认用 X+Z 打开假人管理；旧配置没有组合键时补上默认值。
                if (loaded.comboMenuShortcut == null || loaded.comboMenuShortcut.isBlank()) {
                    loaded.comboMenuShortcut = "X,Z";
                }
                loaded.configVersion = 4;
            }
            if (loaded.configVersion < 5) {
                loaded.configVersion = 5;
            }
            loaded.sanitize();
            return loaded;
        } catch (IOException | RuntimeException e) {
            SafetyFakeplayerReminder.LOGGER.warn("读取配置失败，使用默认值：{}", path, e);
            return new SafetyConfig();
        }
    }

    public void save() {
        sanitize();
        Path path = configPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            SafetyFakeplayerReminder.LOGGER.warn("保存配置失败：{}", path, e);
        }
    }

    public SafetyConfig copy() {
        SafetyConfig copy = new SafetyConfig();
        copy.copyFrom(this);
        return copy;
    }

    public void copyFrom(SafetyConfig other) {
        this.configVersion = other.configVersion;
        this.loginTimeInfo = other.loginTimeInfo;
        this.spawnTip = other.spawnTip;
        this.killThanks = other.killThanks;
        this.fakePlayerCooldownMinutes = other.fakePlayerCooldownMinutes;
        this.sundayReminder = other.sundayReminder;
        this.sundayReminderIntervalMinutes = other.sundayReminderIntervalMinutes;
        this.restartTime = other.restartTime;
        this.scriptDetection = other.scriptDetection;
        this.scriptBurstCount = other.scriptBurstCount;
        this.scriptBurstWindowSeconds = other.scriptBurstWindowSeconds;
        this.scriptPromptCooldownMinutes = other.scriptPromptCooldownMinutes;
        this.mutedGroups = other.mutedGroups == null
                ? new ArrayList<>()
                : new ArrayList<>(other.mutedGroups);
        this.tpsCheck = other.tpsCheck;
        this.tpsThreshold = other.tpsThreshold;
        this.msptThreshold = other.msptThreshold;
        this.questionReply = other.questionReply;
        this.questionReplyCooldownSeconds = other.questionReplyCooldownSeconds;
        this.botTags = other.botTags == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(other.botTags);
        this.favoriteActions = other.favoriteActions == null
                ? new LinkedHashMap<>()
                : copyActions(other.favoriteActions);
        this.favoriteBots = other.favoriteBots == null
                ? new ArrayList<>()
                : new ArrayList<>(other.favoriteBots);
        this.fakePlayerPrefix = other.fakePlayerPrefix;
        this.comboConfigShortcut = other.comboConfigShortcut == null ? "" : other.comboConfigShortcut;
        this.comboMenuShortcut = other.comboMenuShortcut == null ? "" : other.comboMenuShortcut;
        this.fakePlayerTasks = copyTasks(other.fakePlayerTasks);
        this.taskGroups = new ArrayList<>();
        if (other.taskGroups != null) {
            for (FakePlayerTaskGroup group : other.taskGroups) {
                if (group != null) {
                    this.taskGroups.add(group.copy());
                }
            }
        }
        this.taskResume = other.taskResume == null ? null : other.taskResume.copy();
        this.taskCombos = new ArrayList<>();
        if (other.taskCombos != null) {
            for (FakePlayerTaskCombo combo : other.taskCombos) {
                if (combo != null) {
                    this.taskCombos.add(combo.copy());
                }
            }
        }
        this.comboResume = other.comboResume == null ? null : other.comboResume.copy();
        this.comboResumeTaskIndex = other.comboResumeTaskIndex;
        this.comboResumeCycleIndex = other.comboResumeCycleIndex;
        this.comboResumeWaitTicks = other.comboResumeWaitTicks;
        this.taskResumeBotIndex = other.taskResumeBotIndex;
        this.taskResumeActionIndex = other.taskResumeActionIndex;
        this.taskResumePassIndex = other.taskResumePassIndex;
        this.taskResumePassesRemaining = other.taskResumePassesRemaining;
        this.taskResumeWaitTicks = other.taskResumeWaitTicks;
        sanitize();
    }

    public void sanitize() {
        fakePlayerCooldownMinutes = clamp(fakePlayerCooldownMinutes, 1, 1440);
        sundayReminderIntervalMinutes = clamp(sundayReminderIntervalMinutes, 5, 1440);
        scriptBurstCount = clamp(scriptBurstCount, 2, 20);
        scriptBurstWindowSeconds = clamp(scriptBurstWindowSeconds, 10, 600);
        scriptPromptCooldownMinutes = clamp(scriptPromptCooldownMinutes, 1, 1440);
        questionReplyCooldownSeconds = clamp(questionReplyCooldownSeconds, 1, 300);
        tpsThreshold = Math.max(1.0D, Math.min(20.0D, tpsThreshold));
        msptThreshold = Math.max(1.0D, Math.min(1000.0D, msptThreshold));

        if (botTags == null) {
            botTags = new LinkedHashMap<>();
        }
        Map<String, String> cleanedTags = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : botTags.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            String key = entry.getKey().trim().toLowerCase(Locale.ROOT);
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (value.length() > 64) {
                value = value.substring(0, 64);
            }
            cleanedTags.put(key, value);
        }
        botTags = cleanedTags;

        if (favoriteActions == null) {
            favoriteActions = new LinkedHashMap<>();
        }
        Map<String, List<String>> cleanedActions = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : favoriteActions.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                continue;
            }
            String key = entry.getKey().trim().toLowerCase(Locale.ROOT);
            LinkedHashSet<String> commands = new LinkedHashSet<>();
            for (String raw : entry.getValue()) {
                if (raw == null) {
                    continue;
                }
                String command = raw.trim();
                if (command.startsWith("/")) {
                    command = command.substring(1).trim();
                }
                if (command.isEmpty()) {
                    continue;
                }
                if (command.length() > 160) {
                    command = command.substring(0, 160);
                }
                commands.add(command);
                if (commands.size() >= 8) {
                    break;
                }
            }
            if (!commands.isEmpty()) {
                cleanedActions.put(key, new ArrayList<>(commands));
            }
        }
        favoriteActions = cleanedActions;

        if (favoriteBots == null) {
            // 旧配置没有这个字段：补上默认收藏，同时保留用户之后可以取消收藏的能力。
            favoriteBots = new ArrayList<>(List.of("bot_zhenzhuR"));
        }
        List<String> cleanedFavorites = new ArrayList<>();
        for (String entry : favoriteBots) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String key = entry.trim().toLowerCase(Locale.ROOT);
            if (!cleanedFavorites.contains(key)) {
                cleanedFavorites.add(key);
            }
        }
        favoriteBots = cleanedFavorites;

        String value = restartTime == null ? "" : restartTime.trim();
        try {
            LocalTime parsed = LocalTime.parse(value, HH_MM);
            restartTime = String.format("%02d:%02d", parsed.getHour(), parsed.getMinute());
        } catch (DateTimeParseException e) {
            restartTime = "06:05";
        }

        if (mutedGroups == null) {
            mutedGroups = new ArrayList<>();
        }
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String group : mutedGroups) {
            if (group == null) {
                continue;
            }
            String prefix = group.trim();
            if (prefix.endsWith("*")) {
                prefix = prefix.substring(0, prefix.length() - 1).trim();
            }
            if (prefix.isEmpty()) {
                continue;
            }
            // 大小写不敏感去重，但保留用户输入的大小写用于显示。
            String key = prefix.toLowerCase(Locale.ROOT);
            boolean duplicate = cleaned.stream()
                    .anyMatch(existing -> existing.toLowerCase(Locale.ROOT).equals(key));
            if (!duplicate) {
                cleaned.add(prefix);
            }
        }
        mutedGroups = new ArrayList<>(cleaned);

        fakePlayerPrefix = fakePlayerPrefix == null ? "bot_" : fakePlayerPrefix.trim();
        if (fakePlayerPrefix.length() > 32) {
            fakePlayerPrefix = fakePlayerPrefix.substring(0, 32);
        }
        comboConfigShortcut = comboConfigShortcut == null ? "" : comboConfigShortcut.trim();
        comboMenuShortcut = comboMenuShortcut == null ? "" : comboMenuShortcut.trim();

        if (taskGroups == null) {
            taskGroups = new ArrayList<>();
        }
        List<FakePlayerTaskGroup> cleanGroups = new ArrayList<>();
        LinkedHashSet<String> groupIds = new LinkedHashSet<>();
        for (FakePlayerTaskGroup raw : taskGroups) {
            if (raw == null) {
                continue;
            }
            if (raw.id == null || raw.id.isBlank() || groupIds.contains(raw.id)) {
                raw.id = java.util.UUID.randomUUID().toString();
            }
            groupIds.add(raw.id);
            raw.name = raw.name == null ? "" : raw.name.trim();
            if (raw.name.length() > 24) {
                raw.name = raw.name.substring(0, 24);
            }
            if (raw.name.isEmpty()) {
                raw.name = "任务组" + (cleanGroups.size() + 1);
            }
            cleanGroups.add(raw);
            if (cleanGroups.size() >= 24) {
                break;
            }
        }
        taskGroups = cleanGroups;

        if (fakePlayerTasks == null) {
            fakePlayerTasks = new ArrayList<>();
        }
        List<FakePlayerTask> cleanTasks = new ArrayList<>();
        LinkedHashSet<String> taskIds = new LinkedHashSet<>();
        for (FakePlayerTask raw : fakePlayerTasks) {
            if (raw == null) {
                continue;
            }
            FakePlayerTask task = raw;
            if (task.id == null || task.id.isBlank() || taskIds.contains(task.id)) {
                task.id = java.util.UUID.randomUUID().toString();
            }
            taskIds.add(task.id);
            task.name = task.name == null ? "" : task.name.replaceAll("（分享[0-9]+）$", "").trim();
            if (task.name.length() > 32) {
                task.name = task.name.substring(0, 32);
            }
            if (task.name.isEmpty()) {
                task.name = "任务" + (cleanTasks.size() + 1);
            }
            if (task.type == null) {
                task.type = FakePlayerTask.Type.SINGLE;
            }
            task.botName = task.botName == null ? "" : task.botName.trim();
            if (task.botName.length() > 16) {
                task.botName = task.botName.substring(0, 16);
            }
            task.prefix = task.prefix == null ? "bot_" : task.prefix.trim();
            if (task.prefix.length() > 16) {
                task.prefix = task.prefix.substring(0, 16);
            }
            if (task.prefix.isEmpty()) {
                task.prefix = "bot_";
            }
            task.count = clamp(task.count, 1, 64);
            task.groupId = task.groupId == null ? "" : task.groupId.trim();
            if (!task.groupId.isEmpty() && !groupIds.contains(task.groupId)) {
                task.groupId = "";
            }
            task.repeatCount = clamp(task.repeatCount, 0, 999);
            task.uniformDelayTicks = clamp(task.uniformDelayTicks, 0, 72000);
            if (task.actions == null) {
                task.actions = new ArrayList<>();
            }
            List<FakePlayerTask.TaskAction> cleanActions = new ArrayList<>();
            for (FakePlayerTask.TaskAction action : task.actions) {
                if (action == null || action.command == null) {
                    continue;
                }
                String command = action.command.trim();
                if (command.startsWith("/")) {
                    command = command.substring(1).trim();
                }
                if (command.isEmpty()) {
                    continue;
                }
                if (command.length() > 160) {
                    command = command.substring(0, 160);
                }
                cleanActions.add(new FakePlayerTask.TaskAction(command, clamp(action.delayTicks, 0, 72000)));
                if (cleanActions.size() >= 16) {
                    break;
                }
            }
            task.actions = cleanActions;
            cleanTasks.add(task);
            if (cleanTasks.size() >= 24) {
                break;
            }
        }
        fakePlayerTasks = cleanTasks;

        if (taskCombos == null) {
            taskCombos = new ArrayList<>();
        }
        List<FakePlayerTaskCombo> cleanCombos = new ArrayList<>();
        LinkedHashSet<String> comboIds = new LinkedHashSet<>();
        LinkedHashSet<String> comboNames = new LinkedHashSet<>();
        for (FakePlayerTaskCombo raw : taskCombos) {
            if (raw == null) {
                continue;
            }
            FakePlayerTaskCombo combo = raw;
            if (combo.id == null || combo.id.isBlank() || comboIds.contains(combo.id)) {
                combo.id = java.util.UUID.randomUUID().toString();
            }
            comboIds.add(combo.id);
            combo.name = combo.name == null ? "" : combo.name.trim();
            String baseName = combo.name;
            int suffix = 2;
            while (!baseName.isEmpty() && comboNames.contains(baseName.toLowerCase(Locale.ROOT))) {
                baseName = combo.name + " " + suffix++;
            }
            combo.name = baseName.length() > 24 ? baseName.substring(0, 24) : baseName;
            if (combo.name.isEmpty()) {
                combo.name = "任务组合" + (cleanCombos.size() + 1);
            }
            combo.groupId = combo.groupId != null && groupIds.contains(combo.groupId) ? combo.groupId : "";
            comboNames.add(combo.name.toLowerCase(Locale.ROOT));
            List<String> cleanTaskIds = new ArrayList<>();
            if (combo.taskIds != null) {
                for (String taskId : combo.taskIds) {
                    if (taskId != null && taskIds.contains(taskId) && !cleanTaskIds.contains(taskId)) {
                        cleanTaskIds.add(taskId);
                    }
                }
            }
            if (cleanTaskIds.isEmpty()) {
                continue;
            }
            combo.taskIds = cleanTaskIds;
            combo.repeatCount = clamp(combo.repeatCount, 0, 999);
            combo.delayTicks = clamp(combo.delayTicks, 0, 72000);
            cleanCombos.add(combo);
            if (cleanCombos.size() >= 24) {
                break;
            }
        }
        taskCombos = cleanCombos;
        if (comboResume != null) {
            if (comboResume.id == null || !comboIds.contains(comboResume.id)) {
                comboResume = null;
            } else {
                comboResume = comboResume.copy();
                comboResumeTaskIndex = Math.max(0, comboResumeTaskIndex);
                comboResumeCycleIndex = Math.max(0, comboResumeCycleIndex);
                comboResumeWaitTicks = Math.max(0, comboResumeWaitTicks);
            }
        }
        if (comboResume == null) {
            comboResumeTaskIndex = 0;
            comboResumeCycleIndex = 0;
            comboResumeWaitTicks = 0;
        }

        if (taskResume != null) {
            taskResumeBotIndex = Math.max(0, taskResumeBotIndex);
            taskResumeActionIndex = Math.max(0, taskResumeActionIndex);
            taskResumePassIndex = Math.max(1, taskResumePassIndex);
            taskResumePassesRemaining = Math.max(0, taskResumePassesRemaining);
            taskResumeWaitTicks = Math.max(0, taskResumeWaitTicks);
        } else {
            taskResumeBotIndex = 0;
            taskResumeActionIndex = 0;
            taskResumePassIndex = 1;
            taskResumePassesRemaining = 0;
            taskResumeWaitTicks = 0;
        }
    }

    private static List<FakePlayerTask> copyTasks(List<FakePlayerTask> source) {
        List<FakePlayerTask> copy = new ArrayList<>();
        if (source != null) {
            for (FakePlayerTask task : source) {
                if (task != null) {
                    copy.add(task.copy());
                }
            }
        }
        return copy;
    }

    private static Map<String, List<String>> copyActions(Map<String, List<String>> source) {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
        }
        return copy;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir()
                .resolve(SafetyFakeplayerReminder.MOD_ID + ".json");
    }
}
