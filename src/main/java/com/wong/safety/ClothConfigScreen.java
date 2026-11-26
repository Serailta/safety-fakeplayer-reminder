package com.wong.safety;

import com.mojang.blaze3d.platform.InputConstants;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 可选的 Cloth Config 配置页。
 *
 * <p>只在客户端安装了 Cloth Config 时才会加载；没有安装时 Mod Menu 会退回
 * {@link SafetyConfigScreen}。这样既保留原版轻量界面，也给整合包提供统一风格。</p>
 */
public final class ClothConfigScreen {
    private ClothConfigScreen() {
    }

    public static Screen create(Screen parent) {
        SafetyConfig draft = SafetyFakeplayerReminder.CONFIG.copy();
        Minecraft client = Minecraft.getInstance();

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.literal("STAHelp 假人安全提醒"));

        ConfigEntryBuilder entries = builder.entryBuilder();

        ConfigCategory general = builder.getOrCreateCategory(Component.literal("提醒"));
        general.addEntry(entries.startBooleanToggle(Component.literal("登录时显示服务器/现实时间"), draft.loginTimeInfo)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.loginTimeInfo = value)
                .build());
        general.addEntry(entries.startBooleanToggle(Component.literal("召唤假人安全提醒"), draft.spawnTip)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.spawnTip = value)
                .build());
        general.addEntry(entries.startBooleanToggle(Component.literal("击杀假人感谢提示"), draft.killThanks)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.killThanks = value)
                .build());
        general.addEntry(entries.startBooleanToggle(Component.literal("周日重启提醒"), draft.sundayReminder)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.sundayReminder = value)
                .build());
        general.addEntry(entries.startStrField(Component.literal("重启时间（HH:mm，周一）"), draft.restartTime)
                .setDefaultValue("06:05")
                .setSaveConsumer(value -> draft.restartTime = value)
                .build());
        general.addEntry(entries.startStrField(Component.literal("假人名称前缀（留空=所有玩家）"), draft.fakePlayerPrefix)
                .setDefaultValue("bot_")
                .setSaveConsumer(value -> draft.fakePlayerPrefix = value)
                .build());
        general.addEntry(entries.startIntField(Component.literal("周日提醒间隔（分钟）"), draft.sundayReminderIntervalMinutes)
                .setMin(5).setMax(1440)
                .setDefaultValue(60)
                .setSaveConsumer(value -> draft.sundayReminderIntervalMinutes = value)
                .build());

        ConfigCategory cooldown = builder.getOrCreateCategory(Component.literal("冷却与脚本"));
        cooldown.addEntry(entries.startIntField(Component.literal("同一假人提醒冷却（分钟）"), draft.fakePlayerCooldownMinutes)
                .setMin(1).setMax(1440)
                .setDefaultValue(5)
                .setSaveConsumer(value -> draft.fakePlayerCooldownMinutes = value)
                .build());
        cooldown.addEntry(entries.startBooleanToggle(Component.literal("连续召唤脚本检测"), draft.scriptDetection)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.scriptDetection = value)
                .build());
        cooldown.addEntry(entries.startIntField(Component.literal("脚本检测：连续召唤数量"), draft.scriptBurstCount)
                .setMin(2).setMax(20)
                .setDefaultValue(3)
                .setSaveConsumer(value -> draft.scriptBurstCount = value)
                .build());
        cooldown.addEntry(entries.startIntField(Component.literal("脚本检测：时间窗口（秒）"), draft.scriptBurstWindowSeconds)
                .setMin(10).setMax(600)
                .setDefaultValue(90)
                .setSaveConsumer(value -> draft.scriptBurstWindowSeconds = value)
                .build());
        cooldown.addEntry(entries.startIntField(Component.literal("脚本询问冷却（分钟）"), draft.scriptPromptCooldownMinutes)
                .setMin(1).setMax(1440)
                .setDefaultValue(10)
                .setSaveConsumer(value -> draft.scriptPromptCooldownMinutes = value)
                .build());

        ConfigCategory performance = builder.getOrCreateCategory(Component.literal("性能与聊天"));
        performance.addEntry(entries.startBooleanToggle(Component.literal("召唤时检查 TPS/MSPT"), draft.tpsCheck)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.tpsCheck = value)
                .build());
        performance.addEntry(entries.startDoubleField(Component.literal("TPS 告警阈值（低于）"), draft.tpsThreshold)
                .setMin(1.0).setMax(20.0)
                .setDefaultValue(19.5)
                .setSaveConsumer(value -> draft.tpsThreshold = value)
                .build());
        performance.addEntry(entries.startDoubleField(Component.literal("MSPT 告警阈值（高于）"), draft.msptThreshold)
                .setMin(1.0).setMax(1000.0)
                .setDefaultValue(50.0)
                .setSaveConsumer(value -> draft.msptThreshold = value)
                .build());
        performance.addEntry(entries.startBooleanToggle(Component.literal("问号聊天自动回复"), draft.questionReply)
                .setDefaultValue(true)
                .setSaveConsumer(value -> draft.questionReply = value)
                .build());
        performance.addEntry(entries.startIntField(Component.literal("自动回复冷却（秒）"), draft.questionReplyCooldownSeconds)
                .setMin(1).setMax(300)
                .setDefaultValue(10)
                .setSaveConsumer(value -> draft.questionReplyCooldownSeconds = value)
                .build());

        ConfigCategory muted = builder.getOrCreateCategory(Component.literal("提示屏蔽组"));
        muted.addEntry(entries.startStrList(Component.literal("屏蔽前缀（每行一个）"),
                        new ArrayList<>(draft.mutedGroups))
                .setDefaultValue(new ArrayList<>())
                .setSaveConsumer(value -> {
                    draft.mutedGroups = value == null ? new ArrayList<>() : new ArrayList<>(value);
                })
                .build());

        ConfigCategory keys = builder.getOrCreateCategory(Component.literal("快捷键"));
        InputConstants.Key[] configKey = {SafetyFakeplayerReminder.getConfigKey()};
        InputConstants.Key[] menuKey = {SafetyFakeplayerReminder.getFakePlayerMenuKey()};
        keys.addEntry(entries.startKeyCodeField(Component.literal("打开 STAHelp 设置"), configKey[0])
                .setDefaultValue(InputConstants.UNKNOWN)
                .setKeySaveConsumer(value -> configKey[0] = value)
                .build());
        keys.addEntry(entries.startKeyCodeField(Component.literal("打开假人管理菜单"), menuKey[0])
                .setDefaultValue(InputConstants.UNKNOWN)
                .setKeySaveConsumer(value -> menuKey[0] = value)
                .build());
        keys.addEntry(entries.startTextDescription(Component.literal(
                "单键可在此设置；组合键（Ctrl/Shift/Alt）请在 MaLiLib 配置页设置。"
                        + "也可以到“选项 → 控制 → 按键设置 → 杂项”修改；默认均未绑定。"))
                .build());

        // Cloth 的保存按钮先执行 savingRunnable；这里把按键也一并应用。
        builder.setSavingRunnable(() -> {
            SafetyFakeplayerReminder.CONFIG.copyFrom(draft);
            SafetyFakeplayerReminder.CONFIG.save();
            SafetyFakeplayerReminder.reloadConfig();
            SafetyFakeplayerReminder.setConfigKey(configKey[0]);
            SafetyFakeplayerReminder.setFakePlayerMenuKey(menuKey[0]);
            if (client.options != null) {
                client.options.save();
            }
        });

        return builder.build();
    }
}
