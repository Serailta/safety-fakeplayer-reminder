package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** 组间移动任务：复制一份还是直接移动。 */
final class TaskTransferModeScreen extends Screen {
    private static final int PANEL_WIDTH = 400;
    private static final int PANEL_HEIGHT = 170;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final FakePlayerTaskGroup target;
    private final List<String> taskIds;
    private final List<String> comboIds;
    private final Runnable onDone;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    TaskTransferModeScreen(Screen parent, FakePlayerTaskGroup target, List<String> taskIds, Runnable onDone) {
        this(parent, target, taskIds, List.of(), onDone);
    }

    TaskTransferModeScreen(Screen parent, FakePlayerTaskGroup target, List<String> taskIds,
                           List<String> comboIds, Runnable onDone) {
        super(Component.literal("STAHelp 移动任务"));
        this.parent = parent;
        this.target = target;
        this.taskIds = List.copyOf(taskIds);
        this.comboIds = List.copyOf(comboIds);
        this.onDone = onDone;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        addRenderableWidget(Button.builder(Component.literal("复制"), b -> {
                    FakePlayerTaskStore.copyIntoGroup(taskIds, target.id);
                    FakePlayerTaskStore.copyComboIntoGroup(comboIds, target.id);
                    done();
                })
                .bounds(panelLeft + 70, panelTop + panelHeight - 36, 78, 22).build());
        addRenderableWidget(Button.builder(Component.literal("移动"), b -> {
                    FakePlayerTaskStore.setGroup(taskIds, target.id);
                    FakePlayerTaskStore.setComboGroup(comboIds, target.id);
                    done();
                })
                .bounds(panelLeft + 160, panelTop + panelHeight - 36, 78, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent))
                .bounds(panelLeft + panelWidth - 148, panelTop + panelHeight - 36, 78, 22).build());
    }

    private void done() {
        if (onDone != null) {
            onDone.run();
        } else {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("移动任务").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 14, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("目标组：" + target.name), panelLeft + 16, panelTop + 42, 0xFFFFD27A);
        extractor.text(this.font, Component.literal("复制：保留原任务，在目标组新建副本。"), panelLeft + 16, panelTop + 64, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("移动：任务从原组移入目标组。"), panelLeft + 16, panelTop + 80, 0xFFA0A0A0);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
