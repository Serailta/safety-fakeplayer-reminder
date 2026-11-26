package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/** 假人任务运行器：按动作顺序执行、按 tick 延迟。假人上线由用户写入 spawn 动作，任务不自动生成假人。 */
final class FakePlayerTaskManager {
    private static final long NOTICE_MILLIS = 6000L;

    private static ActiveTask active;
    private static ComboRun activeCombo;
    private static String lastNotice;
    private static long noticeUntil;
    private static boolean suppressFeedback;

    /** 任务运行器发出的指令不应触发假人上下线提示。 */
    static boolean isSuppressingFeedback() {
        return suppressFeedback;
    }

    private FakePlayerTaskManager() {
    }

    static boolean isRunning(String taskId) {
        if (active != null && active.task != null && active.task.id.equals(taskId)) {
            return true;
        }
        return activeCombo != null && activeCombo.combo != null
                && activeCombo.combo.taskIds.contains(taskId);
    }

    static boolean isComboRunning(String comboId) {
        return activeCombo != null && activeCombo.combo != null && activeCombo.combo.id.equals(comboId);
    }

    static boolean hasActive() {
        return active != null || activeCombo != null;
    }

    /** 退出服务器时保存断点，不清空任务列表，也不向假人发送停止指令。 */
    static void suspend(Minecraft client) {
        if (activeCombo != null) {
            saveComboResume(activeCombo);
            if (active != null) {
                saveResume(active);
            }
            activeCombo = null;
            active = null;
            lastNotice = null;
            noticeUntil = 0L;
            return;
        }
        if (active == null) {
            return;
        }
        saveResume(active);
        active = null;
        lastNotice = null;
        noticeUntil = 0L;
    }

    /** 登录后自动恢复上次退出时的任务/组合断点。 */
    static void resumeOnJoin(Minecraft client) {
        if (client == null || client.player == null || active != null || activeCombo != null) {
            return;
        }
        FakePlayerTaskCombo comboSnapshot = SafetyFakeplayerReminder.CONFIG.comboResume;
        if (comboSnapshot != null) {
            List<FakePlayerTask> comboTaskList = FakePlayerTaskStore.comboTasks(comboSnapshot);
            if (comboTaskList.isEmpty()) {
                clearComboResume();
            } else {
                ComboRun run = new ComboRun();
                run.combo = comboSnapshot.copy();
                run.tasks = comboTaskList;
                run.taskIndex = Math.min(Math.max(0, SafetyFakeplayerReminder.CONFIG.comboResumeTaskIndex),
                        comboTaskList.size() - 1);
                run.cycleIndex = Math.max(1, SafetyFakeplayerReminder.CONFIG.comboResumeCycleIndex);
                run.waitTicks = Math.max(0, SafetyFakeplayerReminder.CONFIG.comboResumeWaitTicks);
                activeCombo = run;
                FakePlayerTask current = comboTaskList.get(run.taskIndex);
                FakePlayerTask snapshot = SafetyFakeplayerReminder.CONFIG.taskResume;
                if (snapshot != null && current.id.equals(snapshot.id) && hasRunnableActions(snapshot)) {
                    ActiveTask restored = new ActiveTask();
                    restored.combo = run;
                    restored.task = snapshot.copy();
                    restored.targets = FakePlayerTaskStore.targets(restored.task);
                    restored.botIndex = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeBotIndex);
                    restored.actionIndex = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeActionIndex);
                    restored.passIndex = Math.max(1, SafetyFakeplayerReminder.CONFIG.taskResumePassIndex);
                    restored.passesRemaining = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumePassesRemaining);
                    restored.waitTicks = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeWaitTicks);
                    active = restored;
                }
                sendComboResumeNotice(client, run);
                return;
            }
        }

        FakePlayerTask taskSnapshot = SafetyFakeplayerReminder.CONFIG.taskResume;
        if (taskSnapshot == null) {
            return;
        }
        if (!hasRunnableActions(taskSnapshot)) {
            clearResume();
            return;
        }
        ActiveTask run = new ActiveTask();
        run.task = taskSnapshot.copy();
        run.targets = FakePlayerTaskStore.targets(run.task);
        run.botIndex = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeBotIndex);
        run.actionIndex = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeActionIndex);
        run.passIndex = Math.max(1, SafetyFakeplayerReminder.CONFIG.taskResumePassIndex);
        run.passesRemaining = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumePassesRemaining);
        run.waitTicks = Math.max(0, SafetyFakeplayerReminder.CONFIG.taskResumeWaitTicks);
        active = run;
        sendResumeNotice(client, run.task);
    }

    private static void sendComboResumeNotice(Minecraft client, ComboRun run) {
        FakePlayerTask current = run.tasks.get(run.taskIndex);
        MutableComponent line = Component.literal(
                        "您在有假人任务组合的情况下退出了服务器，默认继续任务，如需停止，请点击 ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("[停止]").withStyle(Style.EMPTY
                        .withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer taskstop"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                                "停止当前组合，取消剩余动作并让假人停止动作")))))
                .append(Component.literal("（组合：" + run.combo.name + " / 当前：" + current.name + "）")
                        .withStyle(ChatFormatting.DARK_GRAY));
        SafetyFakeplayerReminder.sendChat(client, line);
    }

    private static void saveComboResume(ComboRun run) {
        if (run == null || run.combo == null) {
            return;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        config.comboResume = run.combo.copy();
        config.comboResumeTaskIndex = run.taskIndex;
        config.comboResumeCycleIndex = run.cycleIndex;
        config.comboResumeWaitTicks = run.waitTicks;
        config.save();
    }

    private static void clearComboResume() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        config.comboResume = null;
        config.comboResumeTaskIndex = 0;
        config.comboResumeCycleIndex = 0;
        config.comboResumeWaitTicks = 0;
        config.save();
    }

    private static void sendResumeNotice(Minecraft client, FakePlayerTask task) {
        MutableComponent line = Component.literal(
                        "您在有假人任务的情况下退出了服务器，默认继续任务，如需停止，请点击 ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal("[停止]").withStyle(Style.EMPTY
                        .withColor(ChatFormatting.RED)
                        .withClickEvent(new ClickEvent.RunCommand("/staFakeplayer taskstop"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                                "停止当前任务，取消剩余动作并让假人停止动作")))))
                .append(Component.literal("（任务：" + (task == null ? "未知任务" : task.name) + "）")
                        .withStyle(ChatFormatting.DARK_GRAY));
        SafetyFakeplayerReminder.sendChat(client, line);
    }

    private static void saveResume(ActiveTask run) {
        if (run == null || run.task == null) {
            return;
        }
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        config.taskResume = run.task.copy();
        config.taskResumeBotIndex = run.botIndex;
        config.taskResumeActionIndex = run.actionIndex;
        config.taskResumePassIndex = run.passIndex;
        config.taskResumePassesRemaining = run.passesRemaining;
        config.taskResumeWaitTicks = run.waitTicks;
        config.save();
    }

    private static void clearResume() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config.taskResume == null) {
            return;
        }
        config.taskResume = null;
        config.taskResumeBotIndex = 0;
        config.taskResumeActionIndex = 0;
        config.taskResumePassIndex = 1;
        config.taskResumePassesRemaining = 0;
        config.taskResumeWaitTicks = 0;
        config.save();
    }

    /** 短暂的任务提示，供 HUD 在任务停止后显示原因；过期后返回 null。 */
    static String notice() {
        return lastNotice != null && System.currentTimeMillis() < noticeUntil ? lastNotice : null;
    }

    static boolean hasHud() {
        return active != null || activeCombo != null || notice() != null;
    }

    private static void notice(String text) {
        lastNotice = text;
        noticeUntil = System.currentTimeMillis() + NOTICE_MILLIS;
    }

    /** HUD 需要的任务运行状态。 */
    record TaskStatus(String name, int remainingCommands, long etaSeconds,
                      int passIndex, int repeatCount,
                      String comboName, int comboTaskIndex, int comboTaskCount) {
    }

    static TaskStatus status() {
        if (activeCombo != null) {
            ComboRun comboRun = activeCombo;
            ActiveTask member = active;
            if (member == null || member.task == null) {
                FakePlayerTask current = comboRun.tasks.get(Math.max(0,
                        Math.min(comboRun.taskIndex, comboRun.tasks.size() - 1)));
                return new TaskStatus(current.name, 0, 0L, comboRun.cycleIndex,
                        comboRun.combo.repeatCount, comboRun.combo.name,
                        comboRun.taskIndex + 1, comboRun.tasks.size());
            }
            TaskStatus base = memberStatus(member);
            return new TaskStatus(base.name(), base.remainingCommands(), base.etaSeconds(),
                    comboRun.cycleIndex, comboRun.combo.repeatCount, comboRun.combo.name,
                    comboRun.taskIndex + 1, comboRun.tasks.size());
        }
        ActiveTask run = active;
        if (run == null || run.task == null) {
            return null;
        }
        return memberStatus(run);
    }

    private static TaskStatus memberStatus(ActiveTask run) {
        if (run == null || run.task == null) {
            return null;
        }
        FakePlayerTask task = run.task;
        int actionCount = task.actions.size();
        int botCount = run.targets.size();
        int perPass = actionCount * botCount;
        long fullPassDelay = 0L;
        for (FakePlayerTask.TaskAction action : task.actions) {
            fullPassDelay += (long) delayFor(task, action) * Math.max(1, botCount);
        }

        int step = stepIndex(run, actionCount, botCount);
        int remainingThisPass = Math.max(0, perPass - step);
        long delayTicks = Math.max(0, run.waitTicks);
        for (int index = step; index < perPass; index++) {
            delayTicks += delayFor(task, task.actions.get(actionFor(task, index, botCount)));
        }
        int extraPasses = task.repeatCount == 0 ? 0 : Math.max(0, run.passesRemaining - 1);
        int remaining = remainingThisPass + extraPasses * perPass;
        long etaTicks = delayTicks + (long) extraPasses * fullPassDelay;
        return new TaskStatus(task.name, remaining, (etaTicks + 19L) / 20L,
                run.passIndex, task.repeatCount, "", 0, 0);
    }

    static void start(Minecraft client, FakePlayerTask task, Screen returnScreen) {
        if (client == null || client.player == null || client.player.connection == null || task == null) {
            return;
        }
        if (active != null) {
            notice("已有任务运行中：" + (active.task == null ? "未知" : active.task.name));
            return;
        }
        FakePlayerTask copy = task.copy();
        List<String> targets = FakePlayerTaskStore.targets(copy);
        if (targets.isEmpty()) {
            notice("没有目标假人，请先配置。");
            return;
        }
        if (!hasRunnableActions(copy)) {
            notice("任务没有有效动作：请填写指令并添加动作。");
            return;
        }
        if (copy.type == FakePlayerTask.Type.SINGLE && FakePlayerTaskStore.isOnline(client, targets.get(0))) {
            client.setScreenAndShow(new FakePlayerTaskConfirmScreen(copy, returnScreen));
            return;
        }
        startNow(client, copy);
    }

    static void startNow(Minecraft client, FakePlayerTask task) {
        if (client == null || client.player == null || task == null) {
            return;
        }
        if (active != null) {
            notice("已有任务运行中。");
            return;
        }
        if (!hasRunnableActions(task)) {
            notice("任务没有有效动作：请填写指令并添加动作。");
            return;
        }
        ActiveTask started = new ActiveTask();
        started.task = task.copy();
        started.targets = FakePlayerTaskStore.targets(started.task);
        started.passesRemaining = started.task.repeatCount;
        lastNotice = null;
        active = started;
        saveResume(started);
    }

    static void startCombo(Minecraft client, FakePlayerTaskCombo combo, Screen returnScreen) {
        if (client == null || client.player == null || client.player.connection == null || combo == null) {
            return;
        }
        if (hasActive()) {
            notice("已有任务或组合运行中。");
            return;
        }
        List<FakePlayerTask> comboTaskList = FakePlayerTaskStore.comboTasks(combo);
        if (comboTaskList.isEmpty()) {
            notice("任务组合里没有有效任务。");
            return;
        }
        for (FakePlayerTask task : comboTaskList) {
            if (!hasRunnableActions(task)) {
                notice("任务 " + task.name + " 没有有效动作。");
                return;
            }
        }
        ComboRun run = new ComboRun();
        run.combo = combo.copy();
        run.tasks = comboTaskList;
        run.taskIndex = 0;
        run.cycleIndex = 1;
        run.waitTicks = 0;
        activeCombo = run;
        boolean started = startComboMember(client, run);
        if (!started) {
            activeCombo = null;
            return;
        }
        saveComboResume(run);
    }

    private static boolean startComboMember(Minecraft client, ComboRun comboRun) {
        FakePlayerTask task = comboRun.tasks.get(comboRun.taskIndex);
        ActiveTask member = new ActiveTask();
        member.combo = comboRun;
        member.task = task.copy();
        member.targets = FakePlayerTaskStore.targets(member.task);
        member.passesRemaining = member.task.repeatCount;
        if (member.targets.isEmpty()) {
            active = null;
            notice("任务 " + task.name + " 没有目标假人。");
            return false;
        }
        active = member;
        saveResume(member);
        saveComboResume(comboRun);
        return true;
    }

    private static void tickCombo(Minecraft client) {
        ComboRun comboRun = activeCombo;
        if (comboRun == null) {
            return;
        }
        if (active != null) {
            tickRunning(client);
            return;
        }
        if (comboRun.waitTicks > 0) {
            comboRun.waitTicks--;
            return;
        }
        if (comboRun.taskIndex + 1 < comboRun.tasks.size()) {
            comboRun.taskIndex++;
        } else {
            comboRun.cycleIndex++;
            if (comboRun.combo.repeatCount > 0 && comboRun.cycleIndex > comboRun.combo.repeatCount) {
                finishCombo();
                return;
            }
            comboRun.taskIndex = 0;
        }
        if (!startComboMember(client, comboRun)) {
            finishCombo();
            return;
        }
        saveComboResume(comboRun);
    }

    private static void finishCombo() {
        ComboRun comboRun = activeCombo;
        active = null;
        activeCombo = null;
        clearResume();
        clearComboResume();
        notice("已完成组合：" + (comboRun == null ? "" : comboRun.combo.name) + "，假人保持在线。");
    }

    static void stop(Minecraft client) {
        if (activeCombo != null) {
            ComboRun comboRun = activeCombo;
            List<String> targets = active == null || active.targets == null
                    ? List.of() : active.targets;
            activeCombo = null;
            active = null;
            clearResume();
            clearComboResume();
            for (String target : targets) {
                send(client, "player " + target + " stop");
            }
            notice("已停止组合：" + comboRun.combo.name + "，当前目标已停止动作。");
            return;
        }
        if (active == null) {
            notice("当前没有运行中的任务。");
            return;
        }
        ActiveTask stopped = active;
        active = null;
        clearResume();
        for (String target : stopped.targets) {
            send(client, "player " + target + " stop");
        }
        notice("已停止：" + (stopped.task == null ? "" : stopped.task.name) + "，目标已停止动作。");
    }

    static void killTask(Minecraft client, FakePlayerTask task) {
        if (client == null || task == null) {
            return;
        }
        List<String> targets = FakePlayerTaskStore.targets(task);
        for (String target : targets) {
            send(client, "player " + target + " kill");
        }
        if (active != null && active.task != null && active.task.id.equals(task.id)) {
            active = null;
            clearResume();
        }
        if (activeCombo != null && activeCombo.combo != null
                && activeCombo.combo.taskIds.contains(task.id)) {
            activeCombo = null;
            active = null;
            clearResume();
            clearComboResume();
        }
        notice("已下线任务目标：" + task.name + "（" + targets.size() + " 个）");
    }

    static void tick(Minecraft client) {
        if (client == null || client.player == null
                || client.player.connection == null) {
            return;
        }
        if (activeCombo != null) {
            tickCombo(client);
            return;
        }
        if (active == null) {
            return;
        }
        tickRunning(client);
    }

    private static void tickRunning(Minecraft client) {
        ActiveTask run = active;
        if (run.waitTicks > 0) {
            run.waitTicks--;
            return;
        }
        boolean parallel = run.task.parallel && run.task.type == FakePlayerTask.Type.MULTI;
        if (parallel) {
            if (run.actionIndex >= run.task.actions.size()) {
                finishPass(run);
                return;
            }
            String target = run.targets.get(run.botIndex);
            FakePlayerTask.TaskAction action = run.task.actions.get(run.actionIndex);
            send(client, FakePlayerTaskStore.commandFor(target, action.command));
            run.waitTicks = delayFor(run.task, action);
            run.botIndex++;
            if (run.botIndex >= run.targets.size()) {
                run.botIndex = 0;
                run.actionIndex++;
            }
            saveResume(run);
            return;
        }

        if (run.botIndex >= run.targets.size()) {
            finishPass(run);
            return;
        }
        if (run.actionIndex >= run.task.actions.size()) {
            run.botIndex++;
            run.actionIndex = 0;
            if (run.botIndex >= run.targets.size()) {
                finishPass(run);
            } else {
                saveResume(run);
            }
            return;
        }
        String target = run.targets.get(run.botIndex);
        FakePlayerTask.TaskAction action = run.task.actions.get(run.actionIndex);
        send(client, FakePlayerTaskStore.commandFor(target, action.command));
        run.waitTicks = delayFor(run.task, action);
        run.actionIndex++;
        saveResume(run);
    }

    private static int stepIndex(ActiveTask run, int actionCount, int botCount) {
        if (actionCount <= 0 || botCount <= 0) {
            return 0;
        }
        return run.task.parallel && run.task.type == FakePlayerTask.Type.MULTI
                ? run.actionIndex * botCount + run.botIndex
                : run.botIndex * actionCount + run.actionIndex;
    }

    private static int actionFor(FakePlayerTask task, int step, int botCount) {
        int actionCount = Math.max(1, task.actions.size());
        return task.parallel && task.type == FakePlayerTask.Type.MULTI
                ? Math.min(actionCount - 1, step / Math.max(1, botCount))
                : step % actionCount;
    }

    private static int delayFor(FakePlayerTask task, FakePlayerTask.TaskAction action) {
        if (task.uniformDelay) {
            return Math.max(0, Math.min(72000, task.uniformDelayTicks));
        }
        return action == null ? 0 : Math.max(0, action.delayTicks);
    }

    private static void finishPass(ActiveTask run) {
        if (run.combo != null) {
            run.combo.waitTicks = Math.max(0, run.combo.combo.delayFor(run.combo.taskIndex));
            active = null;
            saveComboResume(run.combo);
            return;
        }
        if (run.task.repeatCount == 0 || run.passesRemaining > 1) {
            if (run.task.repeatCount > 0) {
                run.passesRemaining--;
            }
            run.passIndex++;
            run.botIndex = 0;
            run.actionIndex = 0;
            run.waitTicks = 0;
            saveResume(run);
            return;
        }
        active = null;
        clearResume();
        notice("已完成：" + run.task.name + "，假人保持在线。");
    }

    private static void abort(String message) {
        active = null;
        notice(message);
    }

    static void reset() {
        active = null;
        activeCombo = null;
        lastNotice = null;
        noticeUntil = 0L;
    }

    private static boolean hasRunnableActions(FakePlayerTask task) {
        if (task == null || task.actions.isEmpty()) {
            return false;
        }
        for (FakePlayerTask.TaskAction action : task.actions) {
            if (action == null || action.command == null || action.command.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static void send(Minecraft client, String command) {
        if (client != null && client.player != null && client.player.connection != null) {
            boolean previous = suppressFeedback;
            suppressFeedback = true;
            try {
                client.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
            } finally {
                suppressFeedback = previous;
            }
        }
    }

    private static final class ActiveTask {
        ComboRun combo;
        FakePlayerTask task;
        List<String> targets = new ArrayList<>();
        int botIndex;
        int actionIndex;
        int waitTicks;
        int passesRemaining;
        int passIndex = 1;
    }

    private static final class ComboRun {
        FakePlayerTaskCombo combo;
        List<FakePlayerTask> tasks = new ArrayList<>();
        int taskIndex;
        int cycleIndex = 1;
        int waitTicks;
    }
}
