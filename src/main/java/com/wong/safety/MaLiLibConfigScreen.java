package com.wong.safety;

import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.config.options.ConfigStringList;
import fi.dy.masa.malilib.gui.GuiConfigsBase;

import java.util.ArrayList;
import java.util.List;

/**
 * MaLiLib 原生配置页。
 *
 * <p>MaLiLib 的配置页与 Cloth Config 是两套界面，但读写的是同一份
 * {@link SafetyConfig}。本页只负责让 MaLiLib 用户从 MaLiLib 的配置
 * 切换器中直接管理 STAHelp；保存逻辑在 {@link #onSettingsChanged()}。</p>
 */
final class MaLiLibConfigScreen extends GuiConfigsBase {
    private final SafetyConfig base;

    private final ConfigBoolean loginTimeInfo;
    private final ConfigBoolean spawnTip;
    private final ConfigBoolean killThanks;
    private final ConfigBoolean sundayReminder;
    private final ConfigBoolean scriptDetection;
    private final ConfigBoolean tpsCheck;
    private final ConfigBoolean questionReply;

    private final ConfigInteger fakePlayerCooldown;
    private final ConfigInteger sundayInterval;
    private final ConfigInteger scriptBurstCount;
    private final ConfigInteger scriptBurstWindow;
    private final ConfigInteger scriptPromptCooldown;
    private final ConfigInteger questionReplyCooldown;

    private final ConfigDouble tpsThreshold;
    private final ConfigDouble msptThreshold;
    private final ConfigString restartTime;
    private final ConfigString fakePlayerPrefix;
    private final ConfigStringList mutedGroups;

    private final List<IConfigBase> options = new ArrayList<>();

    MaLiLibConfigScreen() {
        super(10, 50, SafetyFakeplayerReminder.MOD_ID, null,
                "safety-fakeplayer-reminder.malilib.title");
        setTitle("STAHelp 配置（MaLiLib）");

        SafetyConfig current = SafetyFakeplayerReminder.CONFIG;
        this.base = current == null ? new SafetyConfig() : current;

        loginTimeInfo = bool("login_time_info", base.loginTimeInfo, "登录时间提示",
                "进入服务器时显示服务器世界时间与现实时间。");
        spawnTip = bool("spawn_tip", base.spawnTip, "召唤假人安全提示",
                "检测到 /player <name> spawn 时显示假人安全提示。");
        killThanks = bool("kill_thanks", base.killThanks, "假人退出致谢",
                "检测到 /player <name> kill 时感谢玩家维护生产安全。");
        sundayReminder = bool("sunday_reminder", base.sundayReminder, "周日重启提醒",
                "周日上线时提示周一 06:05 重启，并按间隔重复。");
        scriptDetection = bool("script_detection", base.scriptDetection, "脚本批量召唤检测",
                "连续召唤多个假人时询问是否加入屏蔽组。");
        tpsCheck = bool("tps_check", base.tpsCheck, "召唤时检查 TPS/MSPT",
                "读取 Carpet 的 TPS/MSPT，低于阈值时告警。");
        questionReply = bool("question_reply", base.questionReply, "问号聊天自动回复",
                "本地发送 ? 或 ？？ 时自动接一句话。");

        fakePlayerCooldown = integer("fakeplayer_cooldown_minutes",
                base.fakePlayerCooldownMinutes, 1, 1440, "假人提示冷却（分钟）",
                "同一个假人两次提示之间的最短时间。");
        sundayInterval = integer("sunday_reminder_interval_minutes",
                base.sundayReminderIntervalMinutes, 5, 1440, "周日提醒间隔（分钟）",
                "在线期间重复提示周日重启任务的间隔。");
        scriptBurstCount = integer("script_burst_count",
                base.scriptBurstCount, 2, 20, "脚本检测数量",
                "窗口内召唤多少个不同假人后询问加入屏蔽组。");
        scriptBurstWindow = integer("script_burst_window_seconds",
                base.scriptBurstWindowSeconds, 10, 600, "脚本检测窗口（秒）",
                "统计连续召唤的时间窗口。");
        scriptPromptCooldown = integer("script_prompt_cooldown_minutes",
                base.scriptPromptCooldownMinutes, 1, 1440, "脚本询问冷却（分钟）",
                "同一系列两次询问之间的最短时间。");
        questionReplyCooldown = integer("question_reply_cooldown_seconds",
                base.questionReplyCooldownSeconds, 1, 300, "问号回复冷却（秒）",
                "两次问号自动回复之间的最短时间。");

        tpsThreshold = decimal("tps_threshold", base.tpsThreshold, 1.0D, 20.0D,
                "TPS 告警阈值", "TPS 低于该值时告警。");
        msptThreshold = decimal("mspt_threshold", base.msptThreshold, 1.0D, 1000.0D,
                "MSPT 告警阈值", "MSPT 高于该值时告警。");
        restartTime = new ConfigString("restart_time", base.restartTime,
                "周一重启时间", "格式 HH:mm，例如 06:05。");
        restartTime.setPrettyName("周一重启时间");

        fakePlayerPrefix = new ConfigString("fakeplayer_prefix", base.fakePlayerPrefix,
                "假人名称前缀", "默认 bot_；留空则识别服务器上的所有玩家。");
        fakePlayerPrefix.setPrettyName("假人名称前缀");

        ImmutableList<String> groups = ImmutableList.copyOf(
                base.mutedGroups == null ? List.of() : base.mutedGroups);
        mutedGroups = new ConfigStringList("muted_groups", groups,
                "提示屏蔽组", "每行一个名称前缀；匹配的假人不再显示安全提示。");
        mutedGroups.setPrettyName("提示屏蔽组");

        options.add(loginTimeInfo);
        options.add(spawnTip);
        options.add(killThanks);
        options.add(fakePlayerCooldown);
        options.add(sundayReminder);
        options.add(sundayInterval);
        options.add(restartTime);
        options.add(fakePlayerPrefix);
        options.add(scriptDetection);
        options.add(scriptBurstCount);
        options.add(scriptBurstWindow);
        options.add(scriptPromptCooldown);
        options.add(mutedGroups);
        options.add(tpsCheck);
        options.add(tpsThreshold);
        options.add(msptThreshold);
        options.add(questionReply);
        options.add(questionReplyCooldown);

        // MaLiLib 原生组合键编辑：KeybindMulti 支持 Ctrl/Shift/Alt + 主键。
        if (MaLiLibHotkeys.configHotkey() != null) {
            options.add(MaLiLibHotkeys.configHotkey());
        }
        if (MaLiLibHotkeys.menuHotkey() != null) {
            options.add(MaLiLibHotkeys.menuHotkey());
        }
    }

    private static ConfigBoolean bool(String name, boolean value, String label, String comment) {
        ConfigBoolean option = new ConfigBoolean(name, value, comment);
        option.setPrettyName(label);
        return option;
    }

    private static ConfigInteger integer(String name, int value, int min, int max,
                                         String label, String comment) {
        ConfigInteger option = new ConfigInteger(name, value, min, max, true, comment);
        option.setPrettyName(label);
        return option;
    }

    private static ConfigDouble decimal(String name, double value, double min, double max,
                                        String label, String comment) {
        ConfigDouble option = new ConfigDouble(name, value, min, max, true, comment);
        option.setPrettyName(label);
        return option;
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs() {
        List<ConfigOptionWrapper> wrappers = new ArrayList<>();
        wrappers.add(new ConfigOptionWrapper("STAHelp 假人安全提醒"));
        wrappers.addAll(ConfigOptionWrapper.createFor(options));
        wrappers.add(new ConfigOptionWrapper(
                "单键快捷键：选项 → 控制 → 按键设置 → 杂项；组合键：本页上方两项（支持 Ctrl/Shift/Alt）。"));
        return wrappers;
    }

    @Override
    protected void onSettingsChanged() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }

        config.loginTimeInfo = loginTimeInfo.getBooleanValue();
        config.spawnTip = spawnTip.getBooleanValue();
        config.killThanks = killThanks.getBooleanValue();
        config.sundayReminder = sundayReminder.getBooleanValue();
        config.scriptDetection = scriptDetection.getBooleanValue();
        config.tpsCheck = tpsCheck.getBooleanValue();
        config.questionReply = questionReply.getBooleanValue();

        config.fakePlayerCooldownMinutes = fakePlayerCooldown.getIntegerValue();
        config.sundayReminderIntervalMinutes = sundayInterval.getIntegerValue();
        config.scriptBurstCount = scriptBurstCount.getIntegerValue();
        config.scriptBurstWindowSeconds = scriptBurstWindow.getIntegerValue();
        config.scriptPromptCooldownMinutes = scriptPromptCooldown.getIntegerValue();
        config.questionReplyCooldownSeconds = questionReplyCooldown.getIntegerValue();

        config.tpsThreshold = tpsThreshold.getDoubleValue();
        config.msptThreshold = msptThreshold.getDoubleValue();
        config.restartTime = restartTime.getStringValue();
        config.fakePlayerPrefix = fakePlayerPrefix.getStringValue();
        config.mutedGroups = new ArrayList<>(mutedGroups.getStrings());
        // 组合键由 MaLiLib hotkey 直接编辑，保存时必须写回本模组配置。
        MaLiLibHotkeys.saveToConfig();
        config.save();

        // 重新加载，确保冷却、屏蔽组和阈值立即按新值生效。
        SafetyFakeplayerReminder.reloadConfig();
    }
}
