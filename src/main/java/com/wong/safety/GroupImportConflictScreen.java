package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 同名任务组接收时的对比与合并选择。 */
final class GroupImportConflictScreen extends Screen {
    private static final int PANEL_WIDTH = 640;
    private static final int PANEL_HEIGHT = 430;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final TaskShareHandler.GroupEntry incoming;
    private final FakePlayerTaskGroup local;
    private final String shareId;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    GroupImportConflictScreen(TaskShareHandler.GroupEntry incoming,
                              FakePlayerTaskGroup local, String shareId) {
        super(Component.literal("STAHelp 任务组同名"));
        this.incoming = incoming;
        this.local = local;
        this.shareId = shareId;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        int y = panelTop + panelHeight - 40;

        addRenderableWidget(Button.builder(Component.literal("同时保留"), b ->
                        TaskShareHandler.keepBothGroup(incoming, shareId))
                .bounds(panelLeft + 20, y, 104, 22).build());
        addRenderableWidget(Button.builder(Component.literal("合并归一"), b ->
                        TaskShareHandler.mergeGroup(incoming, shareId, local))
                .bounds(panelLeft + 132, y, 104, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消接收"), b -> {
                    TaskShareHandler.discard(shareId);
                    if (this.minecraft != null) {
                        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen());
                    }
                }).bounds(panelLeft + 244, y, 104, 22).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("已存在同名任务组").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("对比本地与接收任务组，选择接收方式。")
                        .withStyle(ChatFormatting.GRAY), panelLeft + 16, panelTop + 28, 0xFF9AA7B4);

        int left = panelLeft + 18;
        int right = panelLeft + panelWidth / 2 + 8;
        drawGroup(extractor, "本地任务组", local.name,
                FakePlayerTaskStore.groupTasks(local.id).stream().map(t -> t.name).toList(),
                FakePlayerTaskStore.groupCombos(local.id).stream().map(c -> c.name).toList(),
                left, panelTop + 52);
        drawGroup(extractor, "接收任务组", incoming.name,
                incoming.tasks.stream().map(t -> t.name).toList(),
                incoming.combos.stream().map(c -> c.name).toList(),
                right, panelTop + 52);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private void drawGroup(GuiGraphicsExtractor extractor, String heading, String name,
                           java.util.List<String> tasks, java.util.List<String> combos,
                           int x, int y) {
        int width = panelWidth / 2 - 42;
        extractor.text(this.font, Component.literal(heading).withStyle(ChatFormatting.GOLD),
                x, y, 0xFFFFD27A);
        int line = y + 18;
        drawFit(extractor, "名称：" + safe(name), x, line, 0xFFD8E0E8, width);
        line += 14;
        drawFit(extractor, "任务 " + tasks.size() + " 个，组合 " + combos.size() + " 个",
                x, line, 0xFFAEB8C4, width);
        line += 18;
        extractor.text(this.font, Component.literal("任务：").withStyle(ChatFormatting.GRAY),
                x, line, 0xFF8E9AA6);
        line += 12;
        for (int i = 0; i < tasks.size() && i < 10; i++) {
            drawFit(extractor, "· " + safe(tasks.get(i)), x + 8, line, 0xFFD6DEE8, width - 8);
            line += 11;
        }
        line += 6;
        extractor.text(this.font, Component.literal("组合执行：").withStyle(ChatFormatting.GRAY),
                x, line, 0xFF8E9AA6);
        line += 12;
        for (int i = 0; i < combos.size() && i < 6; i++) {
            drawFit(extractor, "· " + safe(combos.get(i)), x + 8, line, 0xFFC7B6FF, width - 8);
            line += 11;
        }
    }

    private void drawFit(GuiGraphicsExtractor extractor, String text, int x, int y,
                         int color, int maxWidth) {
        String value = text == null ? "" : text;
        while (this.font.width(value) > maxWidth && value.length() > 4) {
            value = value.substring(0, value.length() - 1);
        }
        extractor.text(this.font, Component.literal(value), x, y, color);
    }

    @Override
    public void onClose() {
        TaskShareHandler.discard(shareId);
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen());
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
