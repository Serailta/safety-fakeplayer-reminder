package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 新建任务时选择单假人或系列假人。 */
final class FakePlayerTaskTypeScreen extends Screen {
    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 160;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final String groupId;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    FakePlayerTaskTypeScreen(Screen parent) {
        this(parent, "");
    }

    FakePlayerTaskTypeScreen(Screen parent, String groupId) {
        super(Component.literal("STAHelp 假人任务创建"));
        this.parent = parent;
        this.groupId = groupId == null ? "" : groupId;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;

        int y = panelTop + 62;
        Button single = Button.builder(Component.literal("单假人"), b -> create(FakePlayerTask.Type.SINGLE))
                .bounds(panelLeft + 40, y, 100, 22).build();
        addRenderableWidget(single);
        Button multi = Button.builder(Component.literal("多假人"), b -> create(FakePlayerTask.Type.MULTI))
                .bounds(panelLeft + 160, y, 100, 22).build();
        addRenderableWidget(multi);

        Button cancel = Button.builder(Component.literal("返回"), b ->
                        this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen()))
                .bounds(panelLeft + (panelWidth - 70) / 2, panelTop + panelHeight - 30, 70, 22).build();
        addRenderableWidget(cancel);
    }

    private void create(FakePlayerTask.Type type) {
        if (this.minecraft == null) {
            return;
        }
        FakePlayerTask task = FakePlayerTaskStore.create(type, this.minecraft);
        task.groupId = groupId;
        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(task, parent));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("假人任务创建").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 14, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("选择任务类型；创建后进入任务配置。"),
                panelLeft + 16, panelTop + 32, 0xFFA0A0A0);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
