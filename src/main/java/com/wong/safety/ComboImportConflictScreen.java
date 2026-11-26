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
import java.util.UUID;
import java.util.function.Consumer;

/** 同名组合执行的对比与保留选择。 */
final class ComboImportConflictScreen extends Screen {
    private static final int PANEL_WIDTH = 640;
    private static final int PANEL_HEIGHT = 360;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final FakePlayerTaskCombo local;
    private final FakePlayerTaskCombo incoming;
    private final String shareId;
    private final Consumer<String> onFinished;
    private final String groupId;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    ComboImportConflictScreen(FakePlayerTaskCombo local, FakePlayerTaskCombo incoming,
                              String shareId, Consumer<String> onFinished, String groupId) {
        super(Component.literal("STAHelp 组合同名"));
        this.local = local;
        this.incoming = incoming;
        this.shareId = shareId;
        this.onFinished = onFinished;
        this.groupId = groupId;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        int y = panelTop + panelHeight - 40;

        addRenderableWidget(Button.builder(Component.literal("保留本地"), b ->
                        finish(local == null ? incoming.id : local.id))
                .bounds(panelLeft + 20, y, 100, 22).build());
        Button replace = Button.builder(Component.literal("保留接收"), b -> {
            FakePlayerTaskStore.removeCombo(local.id);
            FakePlayerTaskStore.replaceCombo(prepare(incoming));
            finish(incoming.id);
        }).bounds(panelLeft + 128, y, 100, 22).build();
        replace.active = local == null || !FakePlayerTaskManager.isComboRunning(local.id);
        addRenderableWidget(replace);
        addRenderableWidget(Button.builder(Component.literal("同时保留"), b -> {
                    FakePlayerTaskCombo copy = prepare(incoming);
                    copy.name = FakePlayerTaskStore.uniqueComboName(copy.name);
                    FakePlayerTaskStore.replaceCombo(copy);
                    finish(copy.id);
                }).bounds(panelLeft + 236, y, 100, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消接收"), b ->
                        finish(local == null ? incoming.id : local.id))
                .bounds(panelLeft + panelWidth - 84, y, 64, 22).build());
    }

    private FakePlayerTaskCombo prepare(FakePlayerTaskCombo source) {
        FakePlayerTaskCombo copy = source.copy();
        copy.id = UUID.randomUUID().toString();
        copy.groupId = groupId == null ? "" : groupId;
        copy.fillMissingDelays();
        return copy;
    }

    private void finish(String resultId) {
        if (onFinished != null) {
            onFinished.accept(resultId);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("已存在同名组合执行").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("对比成员任务名称，选择保留版本。")
                        .withStyle(ChatFormatting.GRAY), panelLeft + 16, panelTop + 28, 0xFF9AA7B4);
        int left = panelLeft + 18;
        int right = panelLeft + panelWidth / 2 + 8;
        drawCombo(extractor, local, left, panelTop + 52, "本地组合");
        drawCombo(extractor, incoming, right, panelTop + 52, "接收组合");
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private void drawCombo(GuiGraphicsExtractor extractor, FakePlayerTaskCombo combo,
                           int x, int y, String heading) {
        if (combo == null) {
            return;
        }
        int width = panelWidth / 2 - 42;
        extractor.text(this.font, Component.literal(heading).withStyle(ChatFormatting.GOLD),
                x, y, 0xFFFFD27A);
        int line = y + 18;
        drawFit(extractor, "名称：" + safe(combo.name), x, line, 0xFFD8E0E8, width);
        line += 12;
        drawFit(extractor, "循环 " + combo.repeatCount + "，延迟 "
                        + (combo.uniformDelay ? "统一 " + combo.delayTicks + "t" : "独立"),
                x, line, 0xFFAEB8C4, width);
        line += 18;
        extractor.text(this.font, Component.literal("成员任务：").withStyle(ChatFormatting.GRAY),
                x, line, 0xFF8E9AA6);
        line += 12;
        List<String> names = new ArrayList<>();
        for (String id : combo.taskIds) {
            FakePlayerTask task = FakePlayerTaskStore.find(id);
            names.add(task == null ? "任务已删除" : task.name);
        }
        for (int i = 0; i < names.size() && i < 16; i++) {
            drawFit(extractor, (i + 1) + ". " + safe(names.get(i)), x + 8, line,
                    0xFFD6DEE8, width - 8);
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
        finish(local == null ? incoming.id : local.id);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
