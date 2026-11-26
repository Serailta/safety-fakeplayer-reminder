package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 删除任务/任务组的二次确认。 */
final class TaskDeleteConfirmScreen extends Screen {
    private static final int PANEL_WIDTH = 400;
    private static final int PANEL_HEIGHT = 170;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final String message;
    private final Runnable onConfirm;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    TaskDeleteConfirmScreen(Screen parent, String message, Runnable onConfirm) {
        super(Component.literal("STAHelp 删除确认"));
        this.parent = parent;
        this.message = message;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        addRenderableWidget(Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent))
                .bounds(panelLeft + 82, panelTop + panelHeight - 34, 82, 22).build());
        addRenderableWidget(Button.builder(Component.literal("确认删除"), b -> {
                    if (onConfirm != null) {
                        onConfirm.run();
                    }
                })
                .bounds(panelLeft + panelWidth - 164, panelTop + panelHeight - 34, 82, 22).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("删除确认").withStyle(ChatFormatting.RED),
                panelLeft + 16, panelTop + 14, 0xFFFFFFFF);
        int y = panelTop + 42;
        for (String line : wrap(message, panelWidth - 32)) {
            extractor.text(this.font, Component.literal(line), panelLeft + 16, y, 0xFFFFD0D0);
            y += 14;
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private java.util.List<String> wrap(String text, int width) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (this.font.width(line.toString() + c) > width && line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(c);
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }
}
