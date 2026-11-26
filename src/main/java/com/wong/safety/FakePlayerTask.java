package com.wong.safety;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 一个客户端假人任务：单假人或系列假人，按动作列表顺序执行。 */
final class FakePlayerTask {
    enum Type {
        SINGLE,
        MULTI
    }

    public String id = UUID.randomUUID().toString();
    public String name = "";
    public Type type = Type.SINGLE;
    public String botName = "";
    public String prefix = "bot_";
    public int count = 2;
    /** 所属任务组 id；空字符串表示根列表。 */
    public String groupId = "";
    /** 执行遍数；0 表示无限循环。 */
    public int repeatCount = 1;
    /** 多假人任务：true 为并行（按动作轮转），false 为有序（每个假人跑完整套动作）。 */
    public boolean parallel = false;
    /** true 时忽略每条动作的延迟，统一使用 uniformDelayTicks。 */
    public boolean uniformDelay = false;
    public int uniformDelayTicks = 20;
    public List<TaskAction> actions = new ArrayList<>();

    static final class TaskAction {
        public String command = "";
        public int delayTicks = 20;

        TaskAction() {
        }

        TaskAction(String command, int delayTicks) {
            this.command = command;
            this.delayTicks = delayTicks;
        }

        TaskAction copy() {
            return new TaskAction(command, delayTicks);
        }
    }

    FakePlayerTask copy() {
        FakePlayerTask copy = new FakePlayerTask();
        copy.id = id;
        copy.name = name;
        copy.type = type;
        copy.botName = botName;
        copy.prefix = prefix;
        copy.count = count;
        copy.groupId = groupId;
        copy.repeatCount = repeatCount;
        copy.parallel = parallel;
        copy.uniformDelay = uniformDelay;
        copy.uniformDelayTicks = uniformDelayTicks;
        for (TaskAction action : actions) {
            if (action != null) {
                copy.actions.add(action.copy());
            }
        }
        return copy;
    }

    /** 多假人任务的目标名：前缀 + 1..N，例如 bot_a1、bot_a2。 */
    List<String> targetNames() {
        if (type == Type.SINGLE) {
            return botName == null || botName.isBlank() ? List.of() : List.of(botName);
        }
        List<String> names = new ArrayList<>();
        String base = prefix == null ? "" : prefix.trim();
        for (int i = 1; i <= count; i++) {
            names.add(base + i);
        }
        return names;
    }

    String targetSummary() {
        return type == Type.SINGLE
                ? "单假人 · " + (botName == null || botName.isBlank() ? "未选择" : botName)
                : "多假人 · " + (prefix == null ? "" : prefix) + "1.." + count
                        + "（" + count + " 个）";
    }
}
