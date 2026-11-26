package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 假人任务列表：根列表显示任务组和未分组任务，进入任务组后只显示组内任务。 */
final class FakePlayerTaskListScreen extends Screen {
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 360;
    private static final int PAGE_SIZE = 5;
    private static final int ROW_HEIGHT = 48;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final String groupId;
    private final int page;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;

    private final List<Row> rows = new ArrayList<>();
    private final List<Button> enterButtons = new ArrayList<>();
    private final List<Button> startButtons = new ArrayList<>();
    private final List<Button> configButtons = new ArrayList<>();
    private final List<Button> upButtons = new ArrayList<>();
    private final List<Button> downButtons = new ArrayList<>();
    private final List<Button> killButtons = new ArrayList<>();
    private final List<Button> comboStartButtons = new ArrayList<>();
    private final List<Button> comboConfigButtons = new ArrayList<>();
    private final List<Button> comboUpButtons = new ArrayList<>();
    private final List<Button> comboDownButtons = new ArrayList<>();

    FakePlayerTaskListScreen() {
        this(null, "", 0);
    }

    FakePlayerTaskListScreen(Screen parent) {
        this(parent, "", 0);
    }

    FakePlayerTaskListScreen(Screen parent, String groupId) {
        this(parent, groupId, 0);
    }

    FakePlayerTaskListScreen(Screen parent, String groupId, int page) {
        super(Component.literal("STAHelp 假人任务"));
        this.parent = parent;
        this.groupId = groupId == null ? "" : groupId;
        this.page = Math.max(0, page);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        left = panelLeft + 12;
        right = panelLeft + panelWidth - 12;

        rows.clear();
        boolean grouped = !groupId.isBlank();
        if (grouped) {
            for (FakePlayerTaskCombo combo : FakePlayerTaskStore.groupCombos(groupId)) {
                rows.add(Row.combo(combo));
            }
            for (FakePlayerTask task : sortedTasks(FakePlayerTaskStore.groupTasks(groupId))) {
                rows.add(Row.task(task));
            }
        } else {
            for (FakePlayerTaskGroup group : FakePlayerTaskStore.groups()) {
                rows.add(Row.group(group));
            }
            for (FakePlayerTaskCombo combo : FakePlayerTaskStore.rootCombos()) {
                rows.add(Row.combo(combo));
            }
            for (FakePlayerTask task : sortedTasks(FakePlayerTaskStore.rootTasks())) {
                rows.add(Row.task(task));
            }
        }

        int from = Math.min(rows.size(), page * PAGE_SIZE);
        int to = Math.min(rows.size(), from + PAGE_SIZE);
        List<Row> visible = new ArrayList<>(rows.subList(from, to));

        if (grouped) {
            addRenderableWidget(Button.builder(Component.literal("‹ 返回"), b ->
                            returnToRoot())
                    .bounds(left, panelTop + 9, 56, 22).build());
            addRenderableWidget(Button.builder(Component.literal("+ 新建"), b ->
                            this.minecraft.setScreenAndShow(new FakePlayerTaskTypeScreen(this, groupId)))
                    .bounds(right - 124, panelTop + 9, 62, 22).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("+ 新建"), b ->
                            this.minecraft.setScreenAndShow(new FakePlayerTaskTypeScreen(this)))
                    .bounds(right - 190, panelTop + 9, 62, 22).build());
            addRenderableWidget(Button.builder(Component.literal("+ 任务组"), b -> {
                        FakePlayerTaskStore.createGroup();
                        refresh();
                    })
                    .bounds(right - 124, panelTop + 9, 62, 22).build());
        }
        int comboButtonX = grouped ? right - 212 : right - 276;
        addRenderableWidget(Button.builder(Component.literal("+组合执行"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(this, null, groupId)))
                .bounds(comboButtonX, panelTop + 9, 78, 22).build());
        addRenderableWidget(Button.builder(Component.literal("管理"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskManageScreen(this, groupId)))
                .bounds(right - 58, panelTop + 9, 58, 22).build());

        int top = panelTop + 48;
        for (int i = 0; i < visible.size(); i++) {
            Row row = visible.get(i);
            int y = top + i * ROW_HEIGHT;
            int buttonY = y + 14;
            if (row.group != null) {
                Button enter = Button.builder(Component.literal("进入"), b ->
                                this.minecraft.setScreenAndShow(
                                        new FakePlayerTaskListScreen(this, row.group.id, 0)))
                        .bounds(right - 58, buttonY, 58, 22).build();
                addRenderableWidget(enter);
                enterButtons.add(enter);
                continue;
            }
            if (row.combo != null) {
                FakePlayerTaskCombo combo = row.combo;
                boolean running = FakePlayerTaskManager.isComboRunning(combo.id);
                Button up = Button.builder(Component.literal("↑"), b -> moveCombo(combo, -1))
                        .bounds(right - 206, buttonY, 22, 22).build();
                up.active = !running;
                addRenderableWidget(up);
                comboUpButtons.add(up);
                Button down = Button.builder(Component.literal("↓"), b -> moveCombo(combo, 1))
                        .bounds(right - 180, buttonY, 22, 22).build();
                down.active = !running;
                addRenderableWidget(down);
                comboDownButtons.add(down);
                Button start = Button.builder(Component.literal(running ? "停止" : "开始"), b -> toggleComboStart(combo))
                        .bounds(right - 150, buttonY, 50, 22).build();
                addRenderableWidget(start);
                comboStartButtons.add(start);
                Button config = Button.builder(Component.literal("配置"), b -> {
                            if (FakePlayerTaskManager.isComboRunning(combo.id)) {
                                info("组合运行中，停止后才能编辑。");
                                return;
                            }
                            this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(this, combo.copy()));
                        })
                        .bounds(right - 50, buttonY, 46, 22).build();
                addRenderableWidget(config);
                comboConfigButtons.add(config);
                continue;
            }
            FakePlayerTask task = row.task;
            if (task == null) {
                continue;
            }
            Button up = Button.builder(Component.literal("↑"), b -> moveVisible(task, -1))
                    .bounds(right - 206, buttonY, 22, 22).build();
            addRenderableWidget(up);
            upButtons.add(up);

            Button down = Button.builder(Component.literal("↓"), b -> moveVisible(task, 1))
                    .bounds(right - 180, buttonY, 22, 22).build();
            addRenderableWidget(down);
            downButtons.add(down);

            Button start = Button.builder(Component.literal("开始"), b -> toggleStart(task))
                    .bounds(right - 150, buttonY, 50, 22).build();
            addRenderableWidget(start);
            startButtons.add(start);

            Button kill = Button.builder(Component.literal("下线"), b -> {
                        FakePlayerTaskManager.killTask(this.minecraft, task);
                        refresh();
                    })
                    .bounds(right - 96, buttonY, 46, 22).build();
            addRenderableWidget(kill);
            killButtons.add(kill);

            Button config = Button.builder(Component.literal("配置"), b -> {
                        if (FakePlayerTaskManager.isRunning(task.id)) {
                            info("任务运行中，停止后才能编辑。");
                            return;
                        }
                        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(task.copy(), this));
                    })
                    .bounds(right - 50, buttonY, 46, 22).build();
            addRenderableWidget(config);
            configButtons.add(config);
        }

        int footerY = panelTop + panelHeight - 26;
        Button prev = Button.builder(Component.literal("‹ 上一页"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent, groupId, page - 1)))
                .bounds(left, footerY, 74, 22).build();
        prev.active = page > 0;
        addRenderableWidget(prev);

        Button next = Button.builder(Component.literal("下一页 ›"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent, groupId, page + 1)))
                .bounds(left + 80, footerY, 74, 22).build();
        next.active = (page + 1) * PAGE_SIZE < rows.size();
        addRenderableWidget(next);

        Button close = Button.builder(Component.literal("关闭"), b -> returnToManagement())
                .bounds(right - 58, footerY, 58, 22).build();
        addRenderableWidget(close);
        pageRows = visible;
    }

    private List<Row> pageRows = List.of();

    private static List<FakePlayerTask> sortedTasks(List<FakePlayerTask> source) {
        List<FakePlayerTask> result = new ArrayList<>(source);
        result.sort(Comparator.comparingInt(task -> task != null && task.type == FakePlayerTask.Type.MULTI ? 0 : 1));
        return result;
    }

    private void moveCombo(FakePlayerTaskCombo combo, int delta) {
        if (combo == null || FakePlayerTaskManager.isComboRunning(combo.id)) {
            return;
        }
        List<FakePlayerTaskCombo> list = groupId.isBlank()
                ? FakePlayerTaskStore.rootCombos() : FakePlayerTaskStore.groupCombos(groupId);
        int index = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) != null && list.get(i).id.equals(combo.id)) {
                index = i;
                break;
            }
        }
        int target = index + delta;
        if (index < 0 || target < 0 || target >= list.size()) {
            return;
        }
        FakePlayerTaskCombo other = list.get(target);
        if (other != null) {
            FakePlayerTaskStore.swapCombo(combo.id, other.id);
            refresh();
        }
    }

    private void toggleComboStart(FakePlayerTaskCombo combo) {
        if (FakePlayerTaskManager.isComboRunning(combo.id)) {
            FakePlayerTaskManager.stop(this.minecraft);
            refresh();
            return;
        }
        FakePlayerTaskManager.startCombo(this.minecraft, combo, this);
    }

    private void returnToRoot() {
        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent, "", 0));
    }

    private void toggleStart(FakePlayerTask task) {
        if (FakePlayerTaskManager.isRunning(task.id)) {
            FakePlayerTaskManager.stop(this.minecraft);
            refresh();
            return;
        }
        FakePlayerTaskManager.start(this.minecraft, task, this);
    }

    private void moveVisible(FakePlayerTask task, int delta) {
        if (FakePlayerTaskManager.isRunning(task.id)) {
            return;
        }
        List<FakePlayerTask> list = groupId.isBlank()
                ? FakePlayerTaskStore.tasks()
                : FakePlayerTaskStore.groupTasks(groupId);
        int index = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) != null && list.get(i).id.equals(task.id)) {
                index = i;
                break;
            }
        }
        int target = index + delta;
        if (index < 0 || target < 0 || target >= list.size()) {
            return;
        }
        FakePlayerTask other = list.get(target);
        if (other != null) {
            FakePlayerTaskStore.swap(task.id, other.id);
            refresh();
        }
    }

    private void refresh() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent, groupId, page));
        }
    }

    private void info(String text) {
        if (this.minecraft != null) {
            SafetyFakeplayerReminder.sendChat(this.minecraft,
                    Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override
    public void tick() {
        super.tick();
        int taskIndex = 0;
        int comboIndex = 0;
        for (Row row : pageRows) {
            if (row.combo != null) {
                boolean running = FakePlayerTaskManager.isComboRunning(row.combo.id);
                if (comboIndex < comboStartButtons.size()) {
                    comboStartButtons.get(comboIndex).setMessage(Component.literal(running ? "停止" : "开始"));
                }
                if (comboIndex < comboConfigButtons.size()) {
                    comboConfigButtons.get(comboIndex).active = !running;
                }
                if (comboIndex < comboUpButtons.size()) {
                    comboUpButtons.get(comboIndex).active = !running;
                }
                if (comboIndex < comboDownButtons.size()) {
                    comboDownButtons.get(comboIndex).active = !running;
                }
                comboIndex++;
                continue;
            }
            if (row.task == null) {
                continue;
            }
            boolean running = FakePlayerTaskManager.isRunning(row.task.id);
            if (taskIndex < startButtons.size()) {
                startButtons.get(taskIndex).setMessage(Component.literal(running ? "停止" : "开始"));
            }
            if (taskIndex < configButtons.size()) {
                configButtons.get(taskIndex).active = !running;
            }
            if (taskIndex < upButtons.size()) {
                upButtons.get(taskIndex).active = !running;
            }
            if (taskIndex < downButtons.size()) {
                downButtons.get(taskIndex).active = !running;
            }
            taskIndex++;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);

        int top = panelTop + 48;
        for (int i = 0; i < pageRows.size(); i++) {
            int y = top + i * ROW_HEIGHT;
            extractor.fill(left, y, right, y + 44, i % 2 == 0 ? 0x30000000 : 0x40000000);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        FakePlayerTaskGroup group = groupId.isBlank() ? null : FakePlayerTaskStore.findGroup(groupId);
        String title = group == null ? "假人任务" : group.name;
        extractor.text(this.font, Component.literal(title).withStyle(ChatFormatting.WHITE),
                left + (group == null ? 0 : 62), panelTop + 13, 0xFFFFFFFF);
        String hint = group == null
                ? "任务组是文件夹，可收纳单/多假人任务与组合执行；上线请写 spawn 动作。"
                : "组内 " + FakePlayerTaskStore.groupTasks(groupId).size()
                        + " 个任务、" + FakePlayerTaskStore.groupCombos(groupId).size()
                        + " 个组合；返回根列表可查看其他任务组。";
        extractor.text(this.font, Component.literal(hint), left + (group == null ? 0 : 62),
                panelTop + 29, 0xFFA0A0A0);

        if (pageRows.isEmpty()) {
            extractor.text(this.font, Component.literal(group == null
                            ? "还没有任务或任务组。点右上角新建。"
                            : "这个任务组还是空的；可以点“+ 新建”或到管理页加入任务。"),
                    left + 4, top + 10, 0xFFA0A0A0);
        }
        for (int i = 0; i < pageRows.size(); i++) {
            Row row = pageRows.get(i);
            int y = top + i * ROW_HEIGHT;
            if (row.group != null) {
                extractor.text(this.font, Component.literal("▣ " + row.group.name)
                        .withStyle(ChatFormatting.GOLD), left + 4, y + 5, 0xFFFFFFFF);
                int count = FakePlayerTaskStore.groupTasks(row.group.id).size()
                        + FakePlayerTaskStore.groupCombos(row.group.id).size();
                extractor.text(this.font, Component.literal("任务组 · " + count + " 个条目"),
                        left + 4, y + 21, 0xFFA0A0A0);
                continue;
            }
            if (row.combo != null) {
                boolean running = FakePlayerTaskManager.isComboRunning(row.combo.id);
                extractor.text(this.font, Component.literal(row.combo.name)
                        .withStyle(running ? ChatFormatting.GREEN : ChatFormatting.AQUA), left + 4, y + 5, 0xFFFFFFFF);
                int members = row.combo.taskIds == null ? 0 : row.combo.taskIds.size();
                extractor.text(this.font, Component.literal("组合执行 · " + members + " 个任务 · 循环 "
                                + (row.combo.repeatCount == 0 ? "∞" : row.combo.repeatCount)),
                        left + 4, y + 21, 0xFFA0A0A0);
                continue;
            }
            FakePlayerTask task = row.task;
            if (task == null) {
                continue;
            }
            boolean running = FakePlayerTaskManager.isRunning(task.id);
            extractor.text(this.font, Component.literal(task.name)
                    .withStyle(running ? ChatFormatting.GREEN : ChatFormatting.WHITE), left + 4, y + 5, 0xFFFFFFFF);
            extractor.text(this.font, Component.literal(task.targetSummary() + " · 动作 " + task.actions.size()),
                    left + 4, y + 21, 0xFFA0A0A0);
        }

        extractor.text(this.font, Component.literal((page + 1) + " / " + pageCount()),
                right - 160, footerTextY(), 0xFF7E8C9C);
    }

    private int footerTextY() {
        return panelTop + panelHeight - 20;
    }

    private int pageCount() {
        return Math.max(1, (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private void returnToManagement() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerManagementScreen());
        }
    }

    @Override
    public void onClose() {
        returnToManagement();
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
