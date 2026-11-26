package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 卡片管理删除的二次确认；只清收藏和备注，不碰服务器假人。 */
final class CardDeleteConfirmScreen extends Screen {
    private static final Identifier PANEL = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final int count;
    private final Runnable onConfirm;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

    CardDeleteConfirmScreen(Screen parent, int count, Runnable onConfirm) {
        super(Component.literal("确认删除卡片"));
        this.parent = parent;
        this.count = count;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(340, this.width - 16);
        panelHeight = 136;
        left = (this.width - panelWidth) / 2;
        top = (this.height - panelHeight) / 2;

        addRenderableWidget(Button.builder(Component.literal("取消"), b -> this.minecraft.setScreenAndShow(parent))
                .bounds(left + panelWidth - 152, top + panelHeight - 30, 64, 22).build());
        addRenderableWidget(Button.builder(Component.literal("确认删除"), b -> {
            onConfirm.run();
            this.minecraft.setScreenAndShow(parent);
        }).bounds(left + panelWidth - 82, top + panelHeight - 30, 68, 22).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL, left, top, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("确认删除卡片").withStyle(ChatFormatting.WHITE),
                left + 18, top + 14, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("将清除 " + count + " 张卡片的收藏和备注。"),
                left + 18, top + 42, 0xFFE6E6E6);
        extractor.text(this.font, Component.literal("不会下线假人，也不会删除服务器上的假人。"),
                left + 18, top + 62, 0xFFA8B4C0);
        extractor.text(this.font, Component.literal("此操作不可撤销。").withStyle(ChatFormatting.RED),
                left + 18, top + 82, 0xFFFF6B6B);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
