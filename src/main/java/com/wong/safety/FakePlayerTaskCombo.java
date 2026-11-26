package com.wong.safety;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 假人任务组合：按顺序执行多个任务，并可在组合层面循环。 */
final class FakePlayerTaskCombo {
    public String id = UUID.randomUUID().toString();
    public String name = "";
    public List<String> taskIds = new ArrayList<>();
    /** 所属任务组 id；空字符串表示根列表。 */
    public String groupId = "";
    public List<Integer> memberDelays = new ArrayList<>();
    public int repeatCount = 1;
    public boolean uniformDelay = true;
    public int delayTicks = 20;

    FakePlayerTaskCombo copy() {
        FakePlayerTaskCombo copy = new FakePlayerTaskCombo();
        copy.id = id;
        copy.name = name;
        copy.taskIds = new ArrayList<>(taskIds);
        copy.groupId = groupId;
        copy.memberDelays = new ArrayList<>(memberDelays);
        copy.repeatCount = repeatCount;
        copy.uniformDelay = uniformDelay;
        copy.delayTicks = delayTicks;
        return copy;
    }

    int delayFor(int index) {
        if (uniformDelay) {
            return clampDelay(delayTicks);
        }
        if (index < 0 || index >= memberDelays.size() || memberDelays.get(index) == null) {
            return clampDelay(delayTicks);
        }
        return clampDelay(memberDelays.get(index));
    }

    void setDelayFor(int index, int ticks) {
        while (memberDelays.size() <= index) {
            memberDelays.add(clampDelay(delayTicks));
        }
        memberDelays.set(index, clampDelay(ticks));
    }

    void fillMissingDelays() {
        while (memberDelays.size() < taskIds.size()) {
            memberDelays.add(clampDelay(delayTicks));
        }
        while (memberDelays.size() > taskIds.size()) {
            memberDelays.remove(memberDelays.size() - 1);
        }
        for (int i = 0; i < memberDelays.size(); i++) {
            memberDelays.set(i, clampDelay(memberDelays.get(i) == null ? delayTicks : memberDelays.get(i)));
        }
    }

    private static int clampDelay(int value) {
        return Math.max(0, Math.min(72000, value));
    }
}
