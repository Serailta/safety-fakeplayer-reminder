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

/** 从已有任务中挑选组合成员。 */
final class FakePlayerTaskPickScreen extends Screen {
    private static final int PANEL_WIDTH = 480;
    private static final int PANEL_HEIGHT = 330;
    private static final int PAGE_SIZE = 6;
    private static final int ROW_HEIGHT = 30;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final FakePlayerTaskComboEditScreen parent;
    private final Set<String> selected;
    private final int page;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;
    private int pageSize = PAGE_SIZE;

    FakePlayerTaskPickScreen(FakePlayerTaskComboEditScreen parent, Set<String> selected, int page) {
        super(Component.literal("STAHelp 选择已有任务"));
        this.parent = parent;
        this.selected = new LinkedHashSet<>(selected);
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

        int top = panelTop + 42;
        int buttonY = panelTop + panelHeight - 32;
        pageSize = Math.max(1, Math.min(PAGE_SIZE, (buttonY - top - 8) / ROW_HEIGHT));
        List<FakePlayerTask> tasks = FakePlayerTaskStore.tasks();
        int pages = Math.max(1, (tasks.size() + pageSize - 1) / pageSize);
        int safePage = Math.min(page, pages - 1);
        int from = Math.min(tasks.size(), safePage * pageSize);
        int to = Math.min(tasks.size(), from + pageSize);
        for (int i = from; i < to; i++) {
            FakePlayerTask task = tasks.get(i);
            int y = top + (i - from) * ROW_HEIGHT;
            Button check = Button.builder(Component.literal(selected.contains(task.id) ? "[x]" : "[ ]"), b -> {
                        if (!selected.remove(task.id)) {
                            selected.add(task.id);
                        }
                        b.setMessage(Component.literal(selected.contains(task.id) ? "[x]" : "[ ]"));
                    })
                    .bounds(left, y, 22, 22).build();
            addRenderableWidget(check);
            Button label = Button.builder(Component.literal(task.name + "  ·  " + task.targetSummary()), b -> {
                    }).bounds(left + 28, y, right - left - 28, 22).build();
            label.active = false;
            addRenderableWidget(label);
        }
        if (tasks.isEmpty()) {
            Button empty = Button.builder(Component.literal("还没有任务，请先用 +单假人 / +多假人 创建"), b -> {
                    }).bounds(left, top, right - left, 22).build();
            empty.active = false;
            addRenderableWidget(empty);
        }
        addRenderableWidget(Button.builder(Component.literal("加入"), b -> {
                    parent.addMembers(selected);
                })
                .bounds(right - 154, buttonY, 66, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent))
                .bounds(right - 80, buttonY, 66, 22).build());
        addRenderableWidget(Button.builder(Component.literal("‹"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskPickScreen(parent, selected, safePage - 1)))
                .bounds(left, buttonY, 22, 22).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskPickScreen(parent, selected, safePage + 1)))
                .bounds(left + 26, buttonY, 22, 22).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("选择已有任务").withStyle(ChatFormatting.GOLD),
                left, panelTop + 14, 0xFFFFD24A);
        extractor.text(this.font, Component.literal("勾选后点加入；任务本身仍保留在普通任务目录。"),
                left, panelTop + 28, 0xFFA0A0A0);
        int tasks = FakePlayerTaskStore.tasks().size();
        int pages = Math.max(1, (tasks + pageSize - 1) / pageSize);
        extractor.text(this.font, Component.literal((page + 1) + " / " + pages),
                right - 70, panelTop + panelHeight - 26, 0xFF7E8C9C);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
