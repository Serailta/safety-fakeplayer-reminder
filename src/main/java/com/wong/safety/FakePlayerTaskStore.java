package com.wong.safety;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** 假人任务的增删改查。 */
final class FakePlayerTaskStore {
    private FakePlayerTaskStore() {
    }

    static List<FakePlayerTask> tasks() {
        return SafetyFakeplayerReminder.CONFIG.fakePlayerTasks;
    }

    static List<FakePlayerTaskGroup> groups() {
        return SafetyFakeplayerReminder.CONFIG.taskGroups;
    }

    static List<FakePlayerTaskCombo> combos() {
        return SafetyFakeplayerReminder.CONFIG.taskCombos;
    }

    static FakePlayerTaskCombo findCombo(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo != null && id.equals(combo.id)) {
                return combo;
            }
        }
        return null;
    }

    static String nextComboName() {
        int max = 0;
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo == null || combo.name == null) {
                continue;
            }
            String name = combo.name.trim();
            if (name.startsWith("组合执行")) {
                try {
                    max = Math.max(max, Integer.parseInt(name.substring(4).trim()));
                } catch (NumberFormatException ignored) {
                    // 自定义名称，不影响编号。
                }
            }
        }
        return "组合执行" + (max + 1);
    }

    static FakePlayerTaskCombo createCombo() {
        return createCombo("");
    }

    static FakePlayerTaskCombo createCombo(String groupId) {
        FakePlayerTaskCombo combo = new FakePlayerTaskCombo();
        combo.name = nextComboName();
        combo.groupId = findGroup(groupId) == null ? "" : groupId;
        combo.delayTicks = 20;
        combo.repeatCount = 1;
        combos().add(combo);
        save();
        return combo;
    }

    static void replaceCombo(FakePlayerTaskCombo combo) {
        if (combo == null) {
            return;
        }
        for (int i = 0; i < combos().size(); i++) {
            FakePlayerTaskCombo current = combos().get(i);
            if (current != null && current.id.equals(combo.id)) {
                combos().set(i, combo.copy());
                save();
                return;
            }
        }
        combos().add(combo.copy());
        save();
    }

    static void removeCombo(String id) {
        combos().removeIf(combo -> combo != null && combo.id.equals(id));
        save();
    }

    static List<FakePlayerTask> comboTasks(FakePlayerTaskCombo combo) {
        List<FakePlayerTask> result = new ArrayList<>();
        if (combo == null || combo.taskIds == null) {
            return result;
        }
        for (String taskId : combo.taskIds) {
            FakePlayerTask task = find(taskId);
            if (task != null) {
                result.add(task);
            }
        }
        return result;
    }

    static FakePlayerTaskGroup findGroup(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        for (FakePlayerTaskGroup group : groups()) {
            if (group != null && id.equals(group.id)) {
                return group;
            }
        }
        return null;
    }

    static List<FakePlayerTaskCombo> groupCombos(String groupId) {
        List<FakePlayerTaskCombo> result = new ArrayList<>();
        if (groupId == null || groupId.isBlank()) {
            return result;
        }
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo != null && groupId.equals(combo.groupId)) {
                result.add(combo);
            }
        }
        return result;
    }

    static List<FakePlayerTaskCombo> rootCombos() {
        List<FakePlayerTaskCombo> result = new ArrayList<>();
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo != null && (combo.groupId == null || combo.groupId.isBlank())) {
                result.add(combo);
            }
        }
        return result;
    }

    static List<FakePlayerTask> groupTasks(String groupId) {
        List<FakePlayerTask> result = new ArrayList<>();
        if (groupId == null || groupId.isBlank()) {
            return result;
        }
        for (FakePlayerTask task : tasks()) {
            if (task != null && groupId.equals(task.groupId)) {
                result.add(task);
            }
        }
        return result;
    }

    static List<FakePlayerTask> rootTasks() {
        List<FakePlayerTask> result = new ArrayList<>();
        for (FakePlayerTask task : tasks()) {
            if (task != null && (task.groupId == null || task.groupId.isBlank())) {
                result.add(task);
            }
        }
        return result;
    }

    static String nextGroupName() {
        int max = 0;
        for (FakePlayerTaskGroup group : groups()) {
            if (group == null || group.name == null) {
                continue;
            }
            String name = group.name.trim();
            if (name.startsWith("任务组")) {
                try {
                    max = Math.max(max, Integer.parseInt(name.substring(3).trim()));
                } catch (NumberFormatException ignored) {
                    // 自定义组名，不影响自动编号。
                }
            }
        }
        return "任务组" + (max + 1);
    }

    static FakePlayerTaskGroup createGroup() {
        FakePlayerTaskGroup group = new FakePlayerTaskGroup();
        group.name = nextGroupName();
        groups().add(group);
        save();
        return group;
    }

    static void removeGroup(String groupId) {
        FakePlayerTaskGroup group = findGroup(groupId);
        if (group == null) {
            return;
        }
        for (FakePlayerTask task : tasks()) {
            if (task != null && groupId.equals(task.groupId)) {
                task.groupId = "";
            }
        }
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo != null && groupId.equals(combo.groupId)) {
                combo.groupId = "";
            }
        }
        groups().remove(group);
        save();
    }

    static void setComboGroup(Collection<String> comboIds, String groupId) {
        String target = groupId == null ? "" : groupId;
        if (!target.isEmpty() && findGroup(target) == null) {
            return;
        }
        for (String id : comboIds) {
            FakePlayerTaskCombo combo = findCombo(id);
            if (combo != null) {
                combo.groupId = target;
            }
        }
        save();
    }

    static void copyComboIntoGroup(Collection<String> comboIds, String groupId) {
        String target = groupId == null ? "" : groupId;
        if (!target.isEmpty() && findGroup(target) == null) {
            return;
        }
        List<FakePlayerTaskCombo> copies = new ArrayList<>();
        for (String id : comboIds) {
            FakePlayerTaskCombo source = findCombo(id);
            if (source == null) {
                continue;
            }
            FakePlayerTaskCombo copy = source.copy();
            copy.id = java.util.UUID.randomUUID().toString();
            copy.groupId = target;
            copy.name = uniqueComboName(source.name);
            copies.add(copy);
        }
        combos().addAll(copies);
        save();
    }

    static String uniqueComboName(String base) {
        String source = base == null || base.isBlank() ? "组合执行" : base.trim();
        boolean exists = combos().stream().anyMatch(c -> c != null && source.equals(c.name));
        if (!exists) {
            return source;
        }
        int n = 1;
        while (true) {
            String candidate = source + " +" + n;
            final int suffix = n;
            if (combos().stream().noneMatch(c -> c != null && candidate.equals(c.name))) {
                return candidate;
            }
            n++;
        }
    }

    static void setGroup(Collection<String> taskIds, String groupId) {
        String target = groupId == null ? "" : groupId;
        if (!target.isEmpty() && findGroup(target) == null) {
            return;
        }
        for (String id : taskIds) {
            FakePlayerTask task = find(id);
            if (task != null) {
                task.groupId = target;
            }
        }
        save();
    }

    static void copyIntoGroup(Collection<String> taskIds, String groupId) {
        String target = groupId == null ? "" : groupId;
        if (!target.isEmpty() && findGroup(target) == null) {
            return;
        }
        List<FakePlayerTask> copies = new ArrayList<>();
        for (String id : taskIds) {
            FakePlayerTask source = find(id);
            if (source == null) {
                continue;
            }
            FakePlayerTask copy = source.copy();
            copy.id = java.util.UUID.randomUUID().toString();
            copy.name = uniqueCopyName(source.name);
            copy.groupId = target;
            copies.add(copy);
        }
        tasks().addAll(copies);
        save();
    }

    static FakePlayerTask find(String id) {
        if (id == null) {
            return null;
        }
        for (FakePlayerTask task : tasks()) {
            if (task != null && id.equals(task.id)) {
                return task;
            }
        }
        return null;
    }

    static FakePlayerTask findByName(String name) {
        if (name == null) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        for (FakePlayerTask task : tasks()) {
            if (task != null && task.name != null
                    && task.name.trim().toLowerCase(Locale.ROOT).equals(key)) {
                return task;
            }
        }
        return null;
    }

    static String uniqueCopyName(String base) {
        String source = base == null || base.isBlank() ? nextTaskName() : base.trim();
        String candidate = source + " +1";
        int suffix = 2;
        while (findByName(candidate) != null) {
            candidate = source + " +" + suffix++;
        }
        return candidate;
    }

    static String nextTaskName() {
        int max = 0;
        for (FakePlayerTask task : tasks()) {
            if (task == null || task.name == null) {
                continue;
            }
            String name = task.name.trim();
            if (name.startsWith("任务")) {
                try {
                    max = Math.max(max, Integer.parseInt(name.substring(2).trim()));
                } catch (NumberFormatException ignored) {
                    // 用户自定义名字，不影响自动编号。
                }
            }
        }
        return "任务" + (max + 1);
    }

    static FakePlayerTask create(FakePlayerTask.Type type, Minecraft client) {
        FakePlayerTask task = new FakePlayerTask();
        task.type = type == null ? FakePlayerTask.Type.SINGLE : type;
        task.name = nextTaskName();
        if (task.type == FakePlayerTask.Type.SINGLE) {
            List<String> favorites = FakePlayerMenu.favorites(client);
            task.botName = favorites.isEmpty() ? "" : favorites.get(0);
        } else {
            task.prefix = SafetyFakeplayerReminder.CONFIG.fakePlayerPrefix;
            if (task.prefix == null || task.prefix.isBlank()) {
                task.prefix = "bot_";
            }
            task.count = 2;
        }
        return task;
    }

    static void add(FakePlayerTask task) {
        if (task == null) {
            return;
        }
        tasks().add(task);
        save();
    }

    static void replace(FakePlayerTask task) {
        if (task == null) {
            return;
        }
        for (int i = 0; i < tasks().size(); i++) {
            if (tasks().get(i) != null && task.id.equals(tasks().get(i).id)) {
                tasks().set(i, task);
                save();
                return;
            }
        }
        tasks().add(task);
        save();
    }

    static void remove(String id) {
        tasks().removeIf(task -> task != null && task.id.equals(id));
        for (FakePlayerTaskCombo combo : combos()) {
            if (combo != null && combo.taskIds != null) {
                combo.taskIds.removeIf(taskId -> taskId != null && taskId.equals(id));
            }
        }
        combos().removeIf(combo -> combo != null && (combo.taskIds == null || combo.taskIds.isEmpty()));
        save();
    }


    static void swapCombo(String firstId, String secondId) {
        List<FakePlayerTaskCombo> list = combos();
        int first = -1;
        int second = -1;
        for (int i = 0; i < list.size(); i++) {
            FakePlayerTaskCombo combo = list.get(i);
            if (combo == null) {
                continue;
            }
            if (firstId.equals(combo.id)) {
                first = i;
            }
            if (secondId.equals(combo.id)) {
                second = i;
            }
        }
        if (first >= 0 && second >= 0 && first != second) {
            FakePlayerTaskCombo a = list.get(first);
            list.set(first, list.get(second));
            list.set(second, a);
            save();
        }
    }

    static void swap(String firstId, String secondId) {
        List<FakePlayerTask> list = tasks();
        int first = -1;
        int second = -1;
        for (int i = 0; i < list.size(); i++) {
            FakePlayerTask task = list.get(i);
            if (task == null) {
                continue;
            }
            if (firstId.equals(task.id)) {
                first = i;
            }
            if (secondId.equals(task.id)) {
                second = i;
            }
        }
        if (first >= 0 && second >= 0 && first != second) {
            FakePlayerTask a = list.get(first);
            list.set(first, list.get(second));
            list.set(second, a);
            save();
        }
    }

    static void move(String id, int delta) {
        List<FakePlayerTask> list = tasks();
        for (int i = 0; i < list.size(); i++) {
            FakePlayerTask task = list.get(i);
            if (task != null && task.id.equals(id)) {
                int target = i + delta;
                if (target >= 0 && target < list.size()) {
                    list.remove(i);
                    list.add(target, task);
                    save();
                }
                return;
            }
        }
    }

    static String normalize(String fragment) {
        String value = fragment == null ? "" : fragment.trim();
        if (value.startsWith("/")) {
            value = value.substring(1).trim();
        }
        return value.length() > 160 ? value.substring(0, 160) : value;
    }

    static String commandFor(String target, String fragment) {
        String action = normalize(fragment);
        if (action.regionMatches(true, 0, "player ", 0, 7)) {
            return action;
        }
        return "player " + target + " " + action;
    }

    static String targetLabel(FakePlayerTask task) {
        if (task == null) {
            return "";
        }
        if (task.type == FakePlayerTask.Type.SINGLE) {
            return task.botName == null || task.botName.isBlank() ? "未选择假人" : task.botName;
        }
        String prefix = task.prefix == null || task.prefix.isBlank() ? "bot_" : task.prefix;
        return prefix + "1.." + prefix + Math.max(1, task.count);
    }

    static List<String> targets(FakePlayerTask task) {
        if (task == null) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        if (task.type == FakePlayerTask.Type.SINGLE) {
            if (task.botName != null && !task.botName.isBlank()) {
                names.add(task.botName.trim());
            }
            return names;
        }
        String prefix = task.prefix == null ? "" : task.prefix.trim();
        if (prefix.isEmpty()) {
            prefix = "bot_";
        }
        for (int i = 1; i <= Math.max(1, task.count); i++) {
            names.add(prefix + i);
        }
        return names;
    }

    static boolean isOnline(Minecraft client, String name) {
        if (client == null || client.getConnection() == null || name == null) {
            return false;
        }
        String expected = name.toLowerCase(Locale.ROOT);
        return client.getConnection().getOnlinePlayers().stream()
                .anyMatch(info -> info.getProfile().name().toLowerCase(Locale.ROOT).equals(expected));
    }

    static void save() {
        SafetyFakeplayerReminder.CONFIG.save();
    }
}
