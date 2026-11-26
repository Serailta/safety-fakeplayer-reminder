package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 任务/任务组多选管理页。 */
final class FakePlayerTaskManageScreen extends Screen {
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 400;
    private static final int PAGE_SIZE = 7;
    private static final int ROW_HEIGHT = 40;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final String groupId;
    private final int page;
    private final Set<String> selectedGroups = new LinkedHashSet<>();
    private final Set<String> selectedTasks = new LinkedHashSet<>();
    private final Set<String> selectedCombos = new LinkedHashSet<>();
    private final Set<String> expandedGroups = new LinkedHashSet<>();

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;
    private List<Row> pageRows = List.of();
    private final List<Button> checkButtons = new ArrayList<>();
    private int pageSize = PAGE_SIZE;
    private int totalRows;

    FakePlayerTaskManageScreen(Screen parent) {
        this(parent, "", 0, Set.of(), Set.of(), Set.of(), Set.of());
    }

    FakePlayerTaskManageScreen(Screen parent, String groupId) {
        this(parent, groupId, 0, Set.of(), Set.of(), Set.of(), Set.of());
    }

    private FakePlayerTaskManageScreen(Screen parent, int page,
                                       java.util.Collection<String> groups,
                                       java.util.Collection<String> tasks,
                                       java.util.Collection<String> combos) {
        this(parent, "", page, groups, tasks, combos, Set.of());
    }

    private FakePlayerTaskManageScreen(Screen parent, String groupId, int page,
                                       java.util.Collection<String> groups,
                                       java.util.Collection<String> tasks,
                                       java.util.Collection<String> combos,
                                       java.util.Collection<String> expanded) {
        super(Component.literal("STAHelp 任务管理"));
        this.parent = parent;
        this.groupId = groupId == null ? "" : groupId;
        this.page = Math.max(0, page);
        this.selectedGroups.addAll(groups);
        this.selectedTasks.addAll(tasks);
        this.selectedCombos.addAll(combos);
        this.expandedGroups.addAll(expanded);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        left = panelLeft + 12;
        right = panelLeft + panelWidth - 12;

        List<Row> all = new ArrayList<>();
        if (!groupId.isBlank()) {
            for (FakePlayerTaskCombo combo : FakePlayerTaskStore.groupCombos(groupId)) {
                all.add(Row.combo(combo));
            }
            for (FakePlayerTask task : sortedTasks(FakePlayerTaskStore.groupTasks(groupId))) {
                all.add(Row.task(task));
            }
        } else {
            for (FakePlayerTaskGroup group : FakePlayerTaskStore.groups()) {
                all.add(Row.group(group));
                if (expandedGroups.contains(group.id)) {
                    for (FakePlayerTaskCombo combo : FakePlayerTaskStore.groupCombos(group.id)) {
                        all.add(Row.combo(combo));
                    }
                    for (FakePlayerTask task : sortedTasks(FakePlayerTaskStore.groupTasks(group.id))) {
                        all.add(Row.task(task));
                    }
                }
            }
            for (FakePlayerTaskCombo combo : FakePlayerTaskStore.rootCombos()) {
                all.add(Row.combo(combo));
            }
            for (FakePlayerTask task : sortedTasks(FakePlayerTaskStore.rootTasks())) {
                all.add(Row.task(task));
            }
        }
        totalRows = all.size();
        int footerY = panelTop + panelHeight - 28;
        int pagerY = footerY - 26;
        int top = panelTop + 48;
        pageSize = Math.max(1, Math.min(PAGE_SIZE, (pagerY - top - 8) / ROW_HEIGHT));
        int safePage = Math.max(0, Math.min(page, pageCount() - 1));
        if (safePage != page) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                    parent, groupId, safePage, selectedGroups, selectedTasks, selectedCombos, expandedGroups));
            return;
        }
        int from = Math.min(all.size(), safePage * pageSize);
        int to = Math.min(all.size(), from + pageSize);
        pageRows = new ArrayList<>(all.subList(from, to));
        checkButtons.clear();
        for (int i = 0; i < pageRows.size(); i++) {
            Row row = pageRows.get(i);
            int y = top + i * ROW_HEIGHT + 8;
            Button check = Button.builder(checkLabel(row), b -> toggle(row))
                    .bounds(left, y, 30, 22).build();
            addRenderableWidget(check);
            checkButtons.add(check);
            if (row.group != null) {
                boolean expanded = expandedGroups.contains(row.group.id);
                Button expand = Button.builder(Component.literal(expanded ? "▴" : "▾"),
                                b -> toggleExpanded(row.group.id))
                        .bounds(left + 32, y, 20, 22).build();
                addRenderableWidget(expand);
            }
        }

        int closeX = right - 54;
        int footerWidth = Math.max(42, Math.min(84, (closeX - 8 - left - 12) / 4));
        addRenderableWidget(Button.builder(Component.literal("加入组"), b -> joinGroup())
                .bounds(left, footerY, footerWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("移出组"), b -> ungroup())
                .bounds(left + footerWidth + 4, footerY, footerWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("分享"), b -> share())
                .bounds(left + (footerWidth + 4) * 2, footerY, footerWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("删除"), b -> delete())
                .bounds(left + (footerWidth + 4) * 3, footerY, footerWidth, 22).build());

        addRenderableWidget(Button.builder(Component.literal("‹ 上一页"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                                parent, groupId, page - 1, selectedGroups, selectedTasks, selectedCombos, expandedGroups)))
                .bounds(left, pagerY, 70, 22).build());
        addRenderableWidget(Button.builder(Component.literal("下一页 ›"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                                parent, groupId, page + 1, selectedGroups, selectedTasks, selectedCombos, expandedGroups)))
                .bounds(left + 76, pagerY, 70, 22).build());
        addRenderableWidget(Button.builder(Component.literal("完成"), b -> returnToList())
                .bounds(closeX, footerY, 54, 22).build());
        refreshChecks();
    }

    private Component checkLabel(Row row) {
        boolean on = row.group != null
                ? selectedGroups.contains(row.group.id)
                : row.combo != null ? selectedCombos.contains(row.combo.id)
                : selectedTasks.contains(row.task.id);
        return Component.literal(on ? "[x]" : "[ ]");
    }

    private void toggle(Row row) {
        if (row.group != null) {
            if (!selectedGroups.remove(row.group.id)) {
                selectedGroups.add(row.group.id);
            }
        } else if (row.combo != null) {
            if (!selectedCombos.remove(row.combo.id)) {
                selectedCombos.add(row.combo.id);
            }
        } else if (row.task != null) {
            if (!selectedTasks.remove(row.task.id)) {
                selectedTasks.add(row.task.id);
            }
        }
        refreshChecks();
    }

    private void refreshChecks() {
        for (int i = 0; i < checkButtons.size() && i < pageRows.size(); i++) {
            checkButtons.get(i).setMessage(checkLabel(pageRows.get(i)));
        }
    }

    private boolean anyRunning() {
        for (String id : selectedTasks) {
            if (FakePlayerTaskManager.isRunning(id)) {
                return true;
            }
        }
        for (String id : selectedCombos) {
            if (FakePlayerTaskManager.isComboRunning(id)) {
                return true;
            }
        }
        for (String groupId : selectedGroups) {
            for (FakePlayerTask task : FakePlayerTaskStore.groupTasks(groupId)) {
                if (FakePlayerTaskManager.isRunning(task.id)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void joinGroup() {
        if (anyRunning()) {
            info("运行中的任务不能移动，请先停止。");
            return;
        }
        if (selectedTasks.isEmpty() && selectedCombos.isEmpty()) {
            info("请先勾选要加入任务组的任务或组合执行。");
            return;
        }
        this.minecraft.setScreenAndShow(new FakePlayerTaskGroupPickScreen(this,
                new ArrayList<>(selectedTasks), new ArrayList<>(selectedCombos), () ->
                this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                        parent, groupId, page, Set.of(), Set.of(), Set.of(), expandedGroups))));
    }

    private void ungroup() {
        if (anyRunning()) {
            info("运行中的任务不能移动，请先停止。");
            return;
        }
        if (selectedTasks.isEmpty() && selectedCombos.isEmpty()) {
            info("请先勾选要移出任务组的任务或组合执行。");
            return;
        }
        FakePlayerTaskStore.setGroup(selectedTasks, "");
        FakePlayerTaskStore.setComboGroup(selectedCombos, "");
        selectedTasks.clear();
        selectedCombos.clear();
        refresh();
    }

    private void share() {
        if (selectedGroups.isEmpty() && selectedTasks.isEmpty() && selectedCombos.isEmpty()) {
            info("请先勾选任务、任务组或组合执行。");
            return;
        }
        if (!selectedGroups.isEmpty()) {
            for (String id : selectedGroups) {
                FakePlayerTaskGroup group = FakePlayerTaskStore.findGroup(id);
                if (group != null) {
                    TaskShareHandler.shareGroup(this.minecraft, group);
                }
            }
        }
        for (String id : selectedCombos) {
            FakePlayerTaskCombo combo = FakePlayerTaskStore.findCombo(id);
            if (combo != null) {
                TaskShareHandler.shareCombo(this.minecraft, combo);
            }
        }
        for (String id : selectedTasks) {
            FakePlayerTask task = FakePlayerTaskStore.find(id);
            if (task != null) {
                TaskShareHandler.share(this.minecraft, task);
            }
        }
        info("分享已开始；任务组和任务会分别发送。");
    }

    private void delete() {
        if (anyRunning()) {
            info("运行中的任务不能删除，请先停止。");
            return;
        }
        if (selectedGroups.isEmpty() && selectedTasks.isEmpty() && selectedCombos.isEmpty()) {
            info("请先勾选要删除的任务、任务组或组合。");
            return;
        }
        int groups = selectedGroups.size();
        int tasks = selectedTasks.size();
        int combos = selectedCombos.size();
        String message = "将删除 " + tasks + " 个任务";
        if (groups > 0) {
            message += "，" + groups + " 个任务组（组内任务会回到根列表）";
        }
        if (combos > 0) {
            message += "，" + combos + " 个组合（成员任务保留）";
        }
        message += "。此操作不可撤销，确定继续？";
        this.minecraft.setScreenAndShow(new TaskDeleteConfirmScreen(this, message, () -> {
            for (String id : selectedGroups) {
                FakePlayerTaskStore.removeGroup(id);
            }
            for (String id : selectedCombos) {
                FakePlayerTaskStore.removeCombo(id);
            }
            for (String id : selectedTasks) {
                FakePlayerTaskStore.remove(id);
            }
            this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                    parent, groupId, page, Set.of(), Set.of(), Set.of(), expandedGroups));
        }));
    }

    private void refresh() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(
                    parent, groupId, page, selectedGroups, selectedTasks, selectedCombos, expandedGroups));
        }
    }

    private void toggleExpanded(String id) {
        if (!expandedGroups.remove(id)) {
            expandedGroups.add(id);
        }
        refresh();
    }

    private void returnToList() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(null, groupId, 0));
        }
    }

    private static List<FakePlayerTask> sortedTasks(List<FakePlayerTask> source) {
        List<FakePlayerTask> result = new ArrayList<>(source);
        result.sort(java.util.Comparator.comparingInt(task ->
                task != null && task.type == FakePlayerTask.Type.MULTI ? 0 : 1));
        return result;
    }

    private void info(String text) {
        if (this.minecraft != null) {
            SafetyFakeplayerReminder.sendChat(this.minecraft,
                    Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        int top = panelTop + 48;
        for (int i = 0; i < pageRows.size(); i++) {
            int y = top + i * ROW_HEIGHT;
            extractor.fill(left, y, right, y + 36, i % 2 == 0 ? 0x30000000 : 0x40000000);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
        extractor.text(this.font, Component.literal("任务管理").withStyle(ChatFormatting.WHITE),
                left, panelTop + 13, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("勾选任务或任务组，再执行下方操作。"),
                left + 70, panelTop + 16, 0xFFA0A0A0);
        for (int i = 0; i < pageRows.size(); i++) {
            Row row = pageRows.get(i);
            int y = top + i * ROW_HEIGHT;
            if (row.group != null) {
                boolean expanded = expandedGroups.contains(row.group.id);
                extractor.text(this.font, Component.literal("▣ " + row.group.name)
                        .withStyle(ChatFormatting.GOLD), left + 56, y + 5, 0xFFFFFFFF);
                int contents = FakePlayerTaskStore.groupTasks(row.group.id).size()
                        + FakePlayerTaskStore.groupCombos(row.group.id).size();
                extractor.text(this.font, Component.literal((expanded ? "已展开" : "已收起") +
                                " · " + contents + " 个条目，删除后回到根列表"),
                        left + 56, y + 20, 0xFFA0A0A0);
            } else if (row.combo != null) {
                extractor.text(this.font, Component.literal("◇ " + row.combo.name)
                        .withStyle(ChatFormatting.AQUA), left + 38, y + 5, 0xFFFFFFFF);
                extractor.text(this.font, Component.literal("组合执行 · 删除后成员任务保留"),
                        left + 38, y + 20, 0xFFA0A0A0);
                if (FakePlayerTaskManager.isComboRunning(row.combo.id)) {
                    extractor.text(this.font, Component.literal("运行中"), right - 54, y + 12, 0xFF65E6A5);
                }
            } else if (row.task != null) {
                FakePlayerTaskGroup group = FakePlayerTaskStore.findGroup(row.task.groupId);
                String where = group == null ? "根列表" : "组：" + group.name;
                extractor.text(this.font, Component.literal(row.task.name), left + 38, y + 5, 0xFFFFFFFF);
                extractor.text(this.font, Component.literal(row.task.targetSummary() + " · " + where),
                        left + 38, y + 20, 0xFFA0A0A0);
                if (FakePlayerTaskManager.isRunning(row.task.id)) {
                    extractor.text(this.font, Component.literal("运行中"), right - 54, y + 12, 0xFF65E6A5);
                }
            }
        }
        if (pageRows.isEmpty()) {
            extractor.text(this.font, Component.literal("没有任务或任务组。"),
                    left + 4, top + 10, 0xFFA0A0A0);
        }
        extractor.text(this.font, Component.literal((page + 1) + " / " + pageCount()),
                right - 160, panelTop + panelHeight - 20, 0xFF7E8C9C);
    }

    private int pageCount() {
        return Math.max(1, (totalRows + pageSize - 1) / pageSize);
    }

    @Override
    public void onClose() {
        returnToList();
    }

    private static final class Row {
        final FakePlayerTaskGroup group;
        final FakePlayerTask task;
        final FakePlayerTaskCombo combo;

        private Row(FakePlayerTaskGroup group, FakePlayerTask task, FakePlayerTaskCombo combo) {
            this.group = group;
            this.task = task;
            this.combo = combo;
        }

        static Row group(FakePlayerTaskGroup group) {
            return new Row(group, null, null);
        }

        static Row task(FakePlayerTask task) {
            return new Row(null, task, null);
        }

        static Row combo(FakePlayerTaskCombo combo) {
            return new Row(null, null, combo);
        }
    }
}
