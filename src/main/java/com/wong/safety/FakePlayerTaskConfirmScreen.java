package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 单假人任务启动前的在线确认。 */
final class FakePlayerTaskConfirmScreen extends Screen {
    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 160;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final FakePlayerTask task;
    private final Screen returnScreen;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    FakePlayerTaskConfirmScreen(FakePlayerTask task, Screen returnScreen) {
        super(Component.literal("STAHelp 启动任务"));
        this.task = task;
        this.returnScreen = returnScreen;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;

        Button confirm = Button.builder(Component.literal("仍然开始"), b -> {
                    FakePlayerTaskManager.startNow(this.minecraft, task);
                    this.minecraft.setScreenAndShow(returnScreen);
                })
                .bounds(panelLeft + 70, panelTop + panelHeight - 36, 90, 22).build();
        addRenderableWidget(confirm);

        Button cancel = Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(returnScreen))
                .bounds(panelLeft + 180, panelTop + panelHeight - 36, 90, 22).build();
        addRenderableWidget(cancel);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        String target = task == null ? "" : task.botName;
        extractor.text(this.font, Component.literal("目标假人已在线").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 14, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("任务：" + (task == null ? "" : task.name)),
                panelLeft + 16, panelTop + 38, 0xFFD8E0E8);
        extractor.text(this.font, Component.literal("目标：" + target + " 已在线，任务会直接执行动作。"),
                panelLeft + 16, panelTop + 56, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("如果动作中包含上线，可能不会重复 spawn。"),
                panelLeft + 16, panelTop + 74, 0xFF7E8C9C);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
