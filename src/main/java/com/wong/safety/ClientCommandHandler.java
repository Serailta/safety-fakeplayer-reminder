package com.wong.safety;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 纯客户端的 /staFakeplayer 指令。
 *
 * <p>注册为 Fabric 客户端 Brigadier 指令，指令只在本地执行，
 * 不会发往服务器，所以服务器不需要安装本模组，也不会看到未知指令报错。</p>
 */
final class ClientCommandHandler {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private ClientCommandHandler() {
    }

    /**
     * 注册真正的客户端 Brigadier 指令，而不是等指令发出去后再拦截。
     * 这样 /staFakeplayer 会出现在客户端的指令补全里，也不会被当成未知指令
     * 发给服务器；单人/多人环境行为一致。
     */
    static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal("staFakeplayer")
                .executes(context -> {
                    sendHelp(context.getSource().getClient());
                    return 1;
                })
                .then(ClientCommands.literal("help")
                        .executes(context -> {
                            sendHelp(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("Help")
                        .executes(context -> {
                            sendHelp(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("test")
                        .executes(context -> {
                            toggleTest(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("Test")
                        .executes(context -> {
                            toggleTest(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("gui")
                        .executes(context -> {
                            SafetyFakeplayerReminder.openConfig(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("config")
                        .executes(context -> {
                            SafetyFakeplayerReminder.openConfig(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("mute")
                        .then(ClientCommands.argument("prefix", StringArgumentType.word())
                                .executes(context -> {
                                    mute(context.getSource().getClient(),
                                            StringArgumentType.getString(context, "prefix"));
                                    return 1;
                                })))
                .then(ClientCommands.literal("unmute")
                        .then(ClientCommands.argument("prefix", StringArgumentType.word())
                                .executes(context -> {
                                    unmute(context.getSource().getClient(),
                                            StringArgumentType.getString(context, "prefix"));
                                    return 1;
                                })))
                .then(ClientCommands.literal("ignore")
                        .then(ClientCommands.argument("prefix", StringArgumentType.word())
                                .executes(context -> {
                                    ignore(context.getSource().getClient(),
                                            StringArgumentType.getString(context, "prefix"));
                                    return 1;
                                })))
                .then(ClientCommands.literal("list")
                        .executes(context -> {
                            listMuted(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("worldtest")
                        .executes(context -> {
                            wordtest(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("report")
                        .executes(context -> {
                            PerformanceTest.openLatest(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("ss")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!ShareChatHandler.summonById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("分享记录已失效，请让发送者重新分享。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("cmp")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!ShareChatHandler.compareById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("分享记录已失效，请让发送者重新分享。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("sf")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!ShareChatHandler.favoriteById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("分享记录已失效，请让发送者重新分享。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("si")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!ShareChatHandler.importActions(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("分享记录已失效，请让发送者重新分享。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("rt")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!TaskShareHandler.receiveById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("任务分享记录已失效，请让分享者重新发送。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("rtg")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!TaskShareHandler.receiveGroupById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("任务组分享记录已失效，请让分享者重新发送。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("rc")
                        .then(ClientCommands.argument("id", StringArgumentType.word())
                                .executes(context -> {
                                    if (!TaskShareHandler.receiveComboById(
                                            context.getSource().getClient(),
                                            StringArgumentType.getString(context, "id"))) {
                                        SafetyFakeplayerReminder.sendChat(
                                                context.getSource().getClient(),
                                                Component.literal("组合分享记录已失效，请让分享者重新发送。")
                                                        .withStyle(ChatFormatting.GRAY));
                                    }
                                    return 1;
                                })))
                .then(ClientCommands.literal("sharesummon")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(context -> {
                                    FakePlayerMenu.summonToSelf(context.getSource().getClient(),
                                            StringArgumentType.getString(context, "name"));
                                    return 1;
                                })))
                .then(ClientCommands.literal("sharefavorite")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(context -> {
                                    Minecraft client = context.getSource().getClient();
                                    String name = StringArgumentType.getString(context, "name");
                                    boolean added = FakePlayerMenu.addFavorite(name);
                                    SafetyFakeplayerReminder.sendChat(client, Component.literal(
                                                    added ? "已收藏假人：" + name : "假人已在收藏列表：" + name)
                                            .withStyle(added ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                                    return 1;
                                })))
                .then(ClientCommands.literal("taskstop")
                        .executes(context -> {
                            FakePlayerTaskManager.stop(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("manage")
                        .executes(context -> {
                            manage(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("killall")
                        .executes(context -> {
                            killAll(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("status")
                        .executes(context -> {
                            status(context.getSource().getClient());
                            return 1;
                        }))
                .then(ClientCommands.literal("reload")
                        .executes(context -> {
                            reload(context.getSource().getClient());
                            return 1;
                        }))
        );
    }

    private static void sendHelp(Minecraft client) {
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("===== /staFakeplayer 指令 =====")
                        .withStyle(ChatFormatting.GOLD));

        command(client, "/staFakeplayer help", "显示本帮助");
        command(client, "/staFakeplayer test", "开启/关闭周日模拟，并立即显示周日提醒");
        command(client, "/staFakeplayer gui", "打开图形设置界面");
        command(client, "/staFakeplayer mute <前缀>", "把某个系列加入提示屏蔽组");
        command(client, "/staFakeplayer unmute <前缀>", "从屏蔽组移除");
        command(client, "/staFakeplayer ignore <前缀>", "忽略本次脚本询问");
        command(client, "/staFakeplayer list", "查看所有屏蔽组");
        command(client, "/staFakeplayer worldtest", "从 Servux + Carpet 获取服务器状况并分析伪和平（含实体增加速度）");
        command(client, "/staFakeplayer report", "打开最近一次客户端性能测试结果");
        command(client, "/staFakeplayer manage", "打开在线假人管理菜单（也可在按键设置中绑定快捷键）");
        command(client, "/staFakeplayer killall", "下线所有在线 bot_ 假人");
        command(client, "/staFakeplayer taskstop", "停止当前假人任务：取消剩余动作并让假人停止动作，不下线");
        command(client, "/staFakeplayer rtg <id>", "接收任务组分享（聊天栏点击自动填入）");
        command(client, "/staFakeplayer rc <id>", "接收组合执行分享（聊天栏点击自动填入）");
        command(client, "/staFakeplayer status", "查看当前状态");
        command(client, "/staFakeplayer reload", "重新读取配置文件");

        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("自动提醒：/player <名字> spawn 安全提示；/player <名字> kill 致谢；"
                                + "同一假人 " + SafetyFakeplayerReminder.CONFIG.fakePlayerCooldownMinutes
                                + " 分钟内只提醒一次。")
                        .withStyle(ChatFormatting.GRAY));
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("连续召唤 " + SafetyFakeplayerReminder.CONFIG.scriptBurstCount
                                + " 个不同假人时，会询问是否把该系列加入屏蔽组。")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void command(Minecraft client, String usage, String description) {
        MutableComponent clickable = Component.literal(usage)
                .withStyle(ChatFormatting.YELLOW)
                // 只填入聊天框，不直接执行，避免误触。
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.SuggestCommand(usage))
                        .withHoverEvent(new HoverEvent.ShowText(
                                Component.literal("点击填入聊天框：").append(usage))));
        SafetyFakeplayerReminder.sendChat(client,
                clickable.append(Component.literal("  —  " + description)
                        .withStyle(ChatFormatting.GRAY)));
    }

    private static void toggleTest(Minecraft client) {
        boolean enabling = !SafetyFakeplayerReminder.isSundayOverride();
        SafetyFakeplayerReminder.toggleSundayOverride();

        if (enabling) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[测试] 已开启周日模拟；再次执行 /staFakeplayer test 关闭。")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            SafetyFakeplayerReminder.sendSundayReminder(client);
        } else {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[测试] 已关闭周日模拟，恢复真实星期。")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    private static void mute(Minecraft client, String prefix) {
        if (prefix == null || prefix.isBlank()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("用法：/staFakeplayer mute <前缀>，例如 bot_")
                            .withStyle(ChatFormatting.RED));
            return;
        }
        if (SafetyFakeplayerReminder.muteGroup(prefix)) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[屏蔽组] 已加入：" + prefix + "*，该系列不再提示。")
                            .withStyle(ChatFormatting.GREEN));
        } else {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[屏蔽组] 该前缀为空或已经在屏蔽组中。")
                            .withStyle(ChatFormatting.GRAY));
        }
    }

    private static void unmute(Minecraft client, String prefix) {
        if (prefix == null || prefix.isBlank()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("用法：/staFakeplayer unmute <前缀>")
                            .withStyle(ChatFormatting.RED));
            return;
        }
        if (SafetyFakeplayerReminder.unmuteGroup(prefix)) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[屏蔽组] 已移除：" + prefix + "*")
                            .withStyle(ChatFormatting.GREEN));
        } else {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[屏蔽组] 没有找到：" + prefix)
                            .withStyle(ChatFormatting.GRAY));
        }
    }

    private static void ignore(Minecraft client, String prefix) {
        if (prefix == null || prefix.isBlank()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("用法：/staFakeplayer ignore <前缀>")
                            .withStyle(ChatFormatting.RED));
            return;
        }
        SafetyFakeplayerReminder.ignoreScriptPrefix(prefix);
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[屏蔽组] 已忽略本次系列提示：" + prefix + "*（不会写入配置）")
                        .withStyle(ChatFormatting.GRAY));
    }

    private static void listMuted(Minecraft client) {
        List<String> groups = SafetyFakeplayerReminder.mutedGroups();
        if (groups.isEmpty()) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("[屏蔽组] 当前为空。")
                            .withStyle(ChatFormatting.GRAY));
            return;
        }

        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[屏蔽组] 共 " + groups.size() + " 个：")
                        .withStyle(ChatFormatting.GOLD));
        for (String group : groups) {
            SafetyFakeplayerReminder.sendChat(client,
                    Component.literal("  • " + group + "*").withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void wordtest(Minecraft client) {
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[worldtest] 正在向 Servux 请求 TPS / mob_caps，并读取 Carpet tab 数据……")
                        .withStyle(ChatFormatting.GRAY));
        ServuxWorldtest.request(client);
        TpsMonitor.requestRefresh(client);
    }

    private static void manage(Minecraft client) {
        // 指令执行时聊天栏仍在关闭流程中，延后一帧再打开管理页，避免被覆盖。
        client.execute(() -> FakePlayerMenu.showMenu(client));
    }

    private static void killAll(Minecraft client) {
        FakePlayerMenu.killAll(client);
    }

    private static void status(Minecraft client) {
        boolean simulated = SafetyFakeplayerReminder.isSundayOverride();
        String actualDay = chineseDay(ZonedDateTime.now().getDayOfWeek());
        List<String> groups = SafetyFakeplayerReminder.mutedGroups();

        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("===== 假人安全提醒 状态 =====")
                        .withStyle(ChatFormatting.GOLD));
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("重启：周一 " + SafetyFakeplayerReminder.CONFIG.restartTime
                                + "；当前真实星期 " + actualDay
                                + "；周日模拟 " + (simulated ? "开启" : "关闭"))
                        .withStyle(ChatFormatting.WHITE));
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("同一假人冷却：" + SafetyFakeplayerReminder.CONFIG.fakePlayerCooldownMinutes
                                + " 分钟（召唤/致谢分别计时）；屏蔽组：" + groups.size() + " 个")
                        .withStyle(ChatFormatting.GRAY));
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("本地时间：" + ZonedDateTime.now().format(CLOCK))
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void reload(Minecraft client) {
        SafetyFakeplayerReminder.reloadConfig();
        SafetyFakeplayerReminder.sendChat(client,
                Component.literal("[假人安全提醒] 配置已重新读取。")
                        .withStyle(ChatFormatting.GREEN));
    }

    private static String chineseDay(java.time.DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "星期一";
            case TUESDAY -> "星期二";
            case WEDNESDAY -> "星期三";
            case THURSDAY -> "星期四";
            case FRIDAY -> "星期五";
            case SATURDAY -> "星期六";
            case SUNDAY -> "星期日";
        };
    }

}
