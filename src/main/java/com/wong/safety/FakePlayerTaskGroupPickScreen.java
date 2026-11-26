package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** 选择任务组，把任务加入其中；组间移动时再询问复制或移动。 */
final class FakePlayerTaskGroupPickScreen extends Screen {
    private static final int PANEL_WIDTH = 420;
    private static final int PANEL_HEIGHT = 300;
    private static final int PAGE_SIZE = 5;
    private static final int ROW_HEIGHT = 38;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final List<String> taskIds;
    private final List<String> comboIds;
    private final Runnable onDone;
    private final int page;
    private final List<FakePlayerTaskGroup> pageGroups = new ArrayList<>();

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;

    FakePlayerTaskGroupPickScreen(Screen parent, List<String> taskIds, Runnable onDone) {
        this(parent, taskIds, List.of(), onDone, 0);
    }

    FakePlayerTaskGroupPickScreen(Screen parent, List<String> taskIds, List<String> comboIds, Runnable onDone) {
        this(parent, taskIds, comboIds, onDone, 0);
    }

    private FakePlayerTaskGroupPickScreen(Screen parent, List<String> taskIds, List<String> comboIds, Runnable onDone, int page) {
        super(Component.literal("STAHelp 选择任务组"));
        this.parent = parent;
        this.taskIds = taskIds == null ? List.of() : taskIds;
        this.comboIds = comboIds == null ? List.of() : comboIds;
        this.onDone = onDone;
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

        List<FakePlayerTaskGroup> groups = FakePlayerTaskStore.groups();
        int from = Math.min(groups.size(), page * PAGE_SIZE);
        int to = Math.min(groups.size(), from + PAGE_SIZE);
        pageGroups.clear();
        pageGroups.addAll(groups.subList(from, to));

        int top = panelTop + 46;
        for (int i = 0; i < pageGroups.size(); i++) {
            FakePlayerTaskGroup group = pageGroups.get(i);
            int y = top + i * ROW_HEIGHT + 8;
            addRenderableWidget(Button.builder(Component.literal("加入"), b -> choose(group))
                    .bounds(right - 52, y, 52, 22).build());
        }

        int footerY = panelTop + panelHeight - 28;
        addRenderableWidget(Button.builder(Component.literal("+ 新建任务组"), b -> {
                    FakePlayerTaskStore.createGroup();
                    refresh();
                })
                .bounds(left, footerY, 98, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent))
                .bounds(right - 52, footerY, 52, 22).build());

        int pagerY = footerY - 24;
        addRenderableWidget(Button.builder(Component.literal("‹"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskGroupPickScreen(parent, taskIds, comboIds, onDone, page - 1)))
                .bounds(left, pagerY, 24, 22).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskGroupPickScreen(parent, taskIds, comboIds, onDone, page + 1)))
                .bounds(left + 30, pagerY, 24, 22).build());
    }

    private void choose(FakePlayerTaskGroup group) {
        if (group == null || (taskIds.isEmpty() && comboIds.isEmpty())) {
            return;
        }
        boolean sourceGrouped = false;
        for (String id : taskIds) {
            FakePlayerTask task = FakePlayerTaskStore.find(id);
            if (task != null && task.groupId != null && !task.groupId.isBlank()
                    && !task.groupId.equals(group.id)) {
                sourceGrouped = true;
            }
        }
        for (String id : comboIds) {
            FakePlayerTaskCombo combo = FakePlayerTaskStore.findCombo(id);
            if (combo != null && combo.groupId != null && !combo.groupId.isBlank()
                    && !combo.groupId.equals(group.id)) {
                sourceGrouped = true;
            }
        }
        if (sourceGrouped) {
            this.minecraft.setScreenAndShow(new TaskTransferModeScreen(this, group, taskIds, comboIds, onDone));
            return;
        }
        FakePlayerTaskStore.setGroup(taskIds, group.id);
        FakePlayerTaskStore.setComboGroup(comboIds, group.id);
        if (onDone != null) {
            onDone.run();
        } else {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    private void refresh() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskGroupPickScreen(parent, taskIds, comboIds, onDone, page));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        int top = panelTop + 46;
        for (int i = 0; i < pageGroups.size(); i++) {
            int y = top + i * ROW_HEIGHT;
            extractor.fill(left, y, right, y + 34, i % 2 == 0 ? 0x30000000 : 0x40000000);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
        extractor.text(this.font, Component.literal("选择任务组").withStyle(ChatFormatting.WHITE),
                left, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("把选中的任务放入目标组；组间移动会询问复制或移动。"),
                left, panelTop + 28, 0xFFA0A0A0);
        for (int i = 0; i < pageGroups.size(); i++) {
            FakePlayerTaskGroup group = pageGroups.get(i);
            int y = top + i * ROW_HEIGHT;
            int count = FakePlayerTaskStore.groupTasks(group.id).size();
            extractor.text(this.font, Component.literal(group.name), left + 4, y + 6, 0xFFFFFFFF);
            extractor.text(this.font, Component.literal(count + " 个任务"), left + 4, y + 19, 0xFFA0A0A0);
        }
        if (pageGroups.isEmpty()) {
            extractor.text(this.font, Component.literal("还没有任务组；可点左下角新建。"),
                    left + 4, top + 10, 0xFFA0A0A0);
        }
    }
}
