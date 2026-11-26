package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * 全部下线前的二次确认。
 *
 * <p>批量下线会影响机器与加载器，必须先让玩家确认当前机器状态。</p>
 */
final class ConfirmKillAllScreen extends Screen {
    private static final int PANEL_WIDTH = 330;
    private static final int PANEL_HEIGHT = 132;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private int panelLeft;
    private int panelTop;

    ConfirmKillAllScreen(Screen parent) {
        super(Component.literal("STAHelp 确认全部下线"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelLeft = (this.width - PANEL_WIDTH) / 2;
        panelTop = (this.height - PANEL_HEIGHT) / 2;
        int buttonY = panelTop + PANEL_HEIGHT - 30;

        addRenderableWidget(Button.builder(Component.literal("确认全部下线"), button -> {
            FakePlayerMenu.killAll(this.minecraft);
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(parent);
            }
        }).bounds(panelLeft + 22, buttonY, 132, 22).build());

        addRenderableWidget(Button.builder(Component.literal("取消"), button -> onClose())
                .bounds(panelLeft + PANEL_WIDTH - 100, buttonY, 78, 22).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                   float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                panelLeft, panelTop, PANEL_WIDTH, PANEL_HEIGHT);

        extractor.text(this.font, Component.literal("全部下线").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font,
                Component.literal("请确认机器状态再执行").withStyle(ChatFormatting.GOLD),
                panelLeft + 16, panelTop + 38, 0xFFFFD24A);
        extractor.text(this.font,
                Component.literal("这会向所有在线假人发送 kill，可能影响正在运行的机器。"),
                panelLeft + 16, panelTop + 56, 0xFFA0A0A0);
        extractor.text(this.font,
                Component.literal("确认后执行，取消则返回管理界面。"),
                panelLeft + 16, panelTop + 70, 0xFFA0A0A0);

        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}
