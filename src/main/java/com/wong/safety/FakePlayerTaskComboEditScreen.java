package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 任务组合编辑：直接增删成员任务，支持统一/独立延迟。 */
final class FakePlayerTaskComboEditScreen extends Screen {
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 400;
    private static final int PAGE_SIZE = 6;
    private static final int ROW_HEIGHT = 34;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final FakePlayerTaskCombo source;
    private final boolean isNew;
    private final List<String> memberIds;
    private final boolean uniform;
    private final int page;
    private final String loopDraft;
    private final String uniformDraft;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;
    private int pageSize = PAGE_SIZE;
    private String error = "";
    private EditBox loopBox;
    private EditBox uniformBox;
    private final List<EditBox> delayBoxes = new ArrayList<>();
    private final List<String> visibleIds = new ArrayList<>();

    FakePlayerTaskComboEditScreen(Screen parent, FakePlayerTaskCombo combo) {
        this(parent, combo, "");
    }

    FakePlayerTaskComboEditScreen(Screen parent, FakePlayerTaskCombo combo, String groupId) {
        this(parent, combo == null ? FakePlayerTaskStore.createCombo(groupId) : combo,
                combo == null ? List.of() : combo.taskIds, combo == null || combo.uniformDelay,
                0, combo == null ? "1" : String.valueOf(combo.repeatCount),
                combo == null ? "20" : String.valueOf(combo.delayTicks), combo == null);
    }

    private FakePlayerTaskComboEditScreen(Screen parent, FakePlayerTaskCombo source, List<String> memberIds,
                                          boolean uniform, int page, String loopDraft,
                                          String uniformDraft, boolean isNew) {
        super(Component.literal("任务组合"));
        this.parent = parent;
        this.source = source;
        this.isNew = isNew;
        this.memberIds = new ArrayList<>(memberIds);
        this.uniform = uniform;
        this.page = Math.max(0, page);
        this.loopDraft = loopDraft == null ? "1" : loopDraft;
        this.uniformDraft = uniformDraft == null ? "20" : uniformDraft;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        left = panelLeft + 12;
        right = panelLeft + panelWidth - 12;

        int topRow = panelTop + 32;
        addRenderableWidget(Button.builder(Component.literal("+已有"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskPickScreen(this,
                                new LinkedHashSet<>(memberIds), 0)))
                .bounds(left, topRow, 58, 22).build());
        addRenderableWidget(Button.builder(Component.literal("+单假人任务"), b -> createTask(FakePlayerTask.Type.SINGLE))
                .bounds(left + 62, topRow, 76, 22).build());
        addRenderableWidget(Button.builder(Component.literal("+多假人任务"), b -> createTask(FakePlayerTask.Type.MULTI))
                .bounds(left + 142, topRow, 76, 22).build());
        addRenderableWidget(Button.builder(Component.literal(uniform ? "统一延迟：开" : "统一延迟：关"),
                        b -> toggleUniform())
                .bounds(left + 222, topRow, 84, 22).build());
        uniformBox = new EditBox(this.font, left + 310, topRow + 2, 52, 18, Component.literal("统一延迟"));
        uniformBox.setMaxLength(5);
        uniformBox.setValue(uniformDraft);
        uniformBox.setEditable(uniform);
        addRenderableWidget(uniformBox);
        addRenderableWidget(Button.builder(Component.literal("循环"), b -> {
                }).bounds(left + 366, topRow, 40, 22).build()).active = false;
        loopBox = new EditBox(this.font, left + 410, topRow + 2, 38, 18, Component.literal("循环"));
        loopBox.setMaxLength(3);
        loopBox.setValue(loopDraft);
        addRenderableWidget(loopBox);

        int saveY = panelTop + panelHeight - 32;
        int rowsTop = panelTop + 62;
        pageSize = Math.max(1, Math.min(PAGE_SIZE, (saveY - rowsTop - 8) / ROW_HEIGHT));
        int pages = Math.max(1, (memberIds.size() + pageSize - 1) / pageSize);
        int safePage = Math.min(page, pages - 1);
        int from = Math.min(memberIds.size(), safePage * pageSize);
        int to = Math.min(memberIds.size(), from + pageSize);
        visibleIds.clear();
        for (int i = from; i < to; i++) {
            String taskId = memberIds.get(i);
            FakePlayerTask task = FakePlayerTaskStore.find(taskId);
            int y = rowsTop + (i - from) * ROW_HEIGHT;
            final int rowIndex = i;
            String prefix = task == null ? "" : (task.type == FakePlayerTask.Type.SINGLE ? "单 " : "多 ");
            String name = task == null ? "任务已删除" : task.name;
            if (name == null || name.isBlank()) {
                name = task == null ? "任务已删除"
                        : (task.type == FakePlayerTask.Type.SINGLE ? "单假人任务" : "多假人任务");
            }
            Button nameButton = Button.builder(
                            Component.literal((i + 1) + ". " + prefix + name), b -> { })
                    .bounds(left + 4, y, 202, 22).build();
            addRenderableWidget(nameButton);
            Button config = Button.builder(Component.literal("配置"), b -> {
                        FakePlayerTask current = FakePlayerTaskStore.find(taskId);
                        if (current == null) {
                            error = "任务不存在，已从组合移除。";
                            memberIds.remove(taskId);
                            persist();
                            refresh(safePage);
                            return;
                        }
                        persist();
                        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(current.copy(), this));
                    })
                    .bounds(left + 214, y, 48, 22).build();
            config.active = task != null;
            addRenderableWidget(config);
            EditBox delay = new EditBox(this.font, left + 270, y + 2, 56, 18, Component.literal("延迟"));
            delay.setMaxLength(5);
            int value = uniform ? parseInt(uniformDraft, source.delayTicks) : source.delayFor(i);
            delay.setValue(String.valueOf(value));
            delay.setEditable(!uniform);
            addRenderableWidget(delay);
            delayBoxes.add(delay);
            Button up = Button.builder(Component.literal("↑"), b -> move(rowIndex, -1))
                    .bounds(left + 334, y, 22, 22).build();
            up.active = rowIndex > 0;
            addRenderableWidget(up);
            Button down = Button.builder(Component.literal("↓"), b -> move(rowIndex, 1))
                    .bounds(left + 360, y, 22, 22).build();
            down.active = rowIndex < memberIds.size() - 1;
            addRenderableWidget(down);
            Button remove = Button.builder(Component.literal("x"), b -> {
                        persist();
                        memberIds.remove(taskId);
                        persist();
                        refresh(safePage);
                    })
                    .bounds(left + 386, y, 22, 22).build();
            addRenderableWidget(remove);
        }

        addRenderableWidget(Button.builder(Component.literal("保存"), b -> save())
                .bounds(left, saveY, 74, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b -> cancel())
                .bounds(left + 80, saveY, 74, 22).build());
        Button delete = Button.builder(Component.literal("删除"), b -> {
                    if (source == null || FakePlayerTaskManager.isComboRunning(source.id)) {
                        error = "组合正在运行，停止后才能删除。";
                        return;
                    }
                    this.minecraft.setScreenAndShow(new TaskDeleteConfirmScreen(this,
                            "确定删除「" + source.name + "」？成员任务仍保留在任务目录。", () -> {
                                FakePlayerTaskStore.removeCombo(source.id);
                                this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent));
                            }));
                })
                .bounds(left + 160, saveY, 74, 22).build();
        delete.active = !isNew && !FakePlayerTaskManager.isComboRunning(source.id);
        addRenderableWidget(delete);
        Button copyButton = Button.builder(Component.literal("复制"), b -> copy())
                .bounds(right - 76, saveY, 76, 22).build();
        copyButton.active = !isNew && !FakePlayerTaskManager.isComboRunning(source.id);
        addRenderableWidget(copyButton);
        addRenderableWidget(Button.builder(Component.literal("‹"), b -> refresh(safePage - 1))
                .bounds(right - 150, saveY, 20, 22).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b -> refresh(safePage + 1))
                .bounds(right - 124, saveY, 20, 22).build());
    }

    private void createTask(FakePlayerTask.Type type) {
        FakePlayerTask task = FakePlayerTaskStore.create(type, this.minecraft);
        if (source.groupId != null && !source.groupId.isBlank()) {
            task.groupId = source.groupId;
        }
        FakePlayerTaskStore.add(task);
        memberIds.add(task.id);
        persist();
        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(task.copy(), this));
    }

    private void toggleUniform() {
        persist();
        this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(parent, source, memberIds,
                !uniform, page, loopBox == null ? loopDraft : loopBox.getValue(),
                uniformBox == null ? uniformDraft : uniformBox.getValue(), isNew));
    }

    void addMembers(Collection<String> ids) {
        Set<String> merged = new LinkedHashSet<>(memberIds);
        merged.addAll(ids);
        memberIds.clear();
        memberIds.addAll(merged);
        persist();
        this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(parent, source, memberIds,
                uniform, page, loopBox == null ? loopDraft : loopBox.getValue(),
                uniformBox == null ? uniformDraft : uniformBox.getValue(), isNew));
    }

    private void move(int index, int delta) {
        int target = index + delta;
        if (index < 0 || target < 0 || target >= memberIds.size()) {
            return;
        }
        persist();
        String id = memberIds.remove(index);
        memberIds.add(target, id);
        persist();
        refresh(index / Math.max(1, pageSize));
    }

    private void persist() {
        source.taskIds = new ArrayList<>(memberIds);
        source.uniformDelay = uniform;
        source.repeatCount = parseInt(loopBox == null ? loopDraft : loopBox.getValue(), 1, 0, 999);
        source.delayTicks = parseInt(uniformBox == null ? uniformDraft : uniformBox.getValue(), 20, 0, 72000);
        source.fillMissingDelays();
        if (!uniform) {
            for (int i = 0; i < delayBoxes.size() && i < visibleIds.size(); i++) {
                int index = memberIds.indexOf(visibleIds.get(i));
                if (index >= 0) {
                    source.setDelayFor(index, parseInt(delayBoxes.get(i).getValue(), source.delayTicks));
                }
            }
        }
        FakePlayerTaskStore.replaceCombo(source);
    }

    private void save() {
        if (FakePlayerTaskManager.isComboRunning(source.id)) {
            error = "组合正在运行，停止后才能编辑。";
            return;
        }
        if (memberIds.isEmpty()) {
            error = "至少选择一个任务。";
            return;
        }
        persist();
        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent));
    }

    private void cancel() {
        if (isNew) {
            FakePlayerTaskStore.removeCombo(source.id);
        }
        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(parent));
    }

    @Override
    public void onClose() {
        cancel();
    }

    private void copy() {
        if (FakePlayerTaskManager.isComboRunning(source.id)) {
            error = "组合正在运行，停止后才能复制。";
            return;
        }
        persist();
        FakePlayerTaskCombo copy = source.copy();
        copy.id = java.util.UUID.randomUUID().toString();
        copy.name = FakePlayerTaskStore.nextComboName();
        FakePlayerTaskStore.replaceCombo(copy);
        this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(parent, copy));
    }

    private void refresh(int targetPage) {
        this.minecraft.setScreenAndShow(new FakePlayerTaskComboEditScreen(parent, source, memberIds,
                uniform, Math.max(0, targetPage), loopBox == null ? loopDraft : loopBox.getValue(),
                uniformBox == null ? uniformDraft : uniformBox.getValue(), isNew));
    }

    private int pageCount() {
        return Math.max(1, (memberIds.size() + pageSize - 1) / pageSize);
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Math.max(0, Math.min(72000, Integer.parseInt(raw.trim())));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int parseInt(String raw, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("任务组合").withStyle(ChatFormatting.GOLD),
                left, panelTop + 12, 0xFFFFD24A);
        extractor.text(this.font, Component.literal(source.name).withStyle(ChatFormatting.GRAY),
                left + 74, panelTop + 12, 0xFFA0A0A0);
        if (!error.isBlank()) {
            extractor.text(this.font, Component.literal(error).withStyle(ChatFormatting.RED),
                    left, panelTop + 52, 0xFFFF7070);
        }
        int pages = pageCount();
        extractor.text(this.font, Component.literal((Math.min(page, pages - 1) + 1) + " / " + pages),
                right - 100, panelTop + 55, 0xFF7E8C9C);
        int rowsTop = panelTop + 62;
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
