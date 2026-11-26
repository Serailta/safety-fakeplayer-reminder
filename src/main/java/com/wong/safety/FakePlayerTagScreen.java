package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 单个假人的客户端标注编辑页。
 *
 * <p>标注只保存在 STAHelp 的本地 JSON 配置里，不会发送到服务器；
 * 默认给 {@code bot_zhenzhuR} 标注“服务器传送系统所需bot”。</p>
 */
final class FakePlayerTagScreen extends Screen {
    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 170;

    private final String botName;
    private final Screen parent;
    private EditBox tagBox;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    FakePlayerTagScreen(String botName) {
        this(botName, null);
    }

    FakePlayerTagScreen(String botName, Screen parent) {
        super(Component.literal("标注假人：" + botName));
        this.botName = botName;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int width = Math.min(PANEL_WIDTH, this.width - 24);
        int height = Math.min(PANEL_HEIGHT, this.height - 24);
        panelWidth = width;
        panelHeight = height;
        panelLeft = (this.width - width) / 2;
        panelTop = (this.height - height) / 2;

        tagBox = new EditBox(this.font, panelLeft + 18, panelTop + 56,
                width - 36, 20, Component.literal("假人标注"));
        tagBox.setMaxLength(64);
        tagBox.setHint(Component.literal("例如：服务器传送系统所需bot"));
        tagBox.setValue(FakePlayerMenu.tagOf(botName));
        addRenderableWidget(tagBox);
        setInitialFocus(tagBox);

        addRenderableWidget(Button.builder(Component.literal("保存"), button -> saveAndReturn())
                .bounds(panelLeft + 18, panelTop + height - 34, 80, 22).build());
        addRenderableWidget(Button.builder(Component.literal("清除标注"), button -> {
            FakePlayerMenu.setTag(botName, "");
            returnToManagement();
        }).bounds(panelLeft + 106, panelTop + height - 34, 92, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), button -> returnToManagement())
                .bounds(panelLeft + width - 84, panelTop + height - 34, 66, 22).build());
    }

    private void saveAndReturn() {
        FakePlayerMenu.setTag(botName, tagBox.getValue());
        returnToManagement();
    }

    private void returnToManagement() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerManagementScreen());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                   float partialTick) {
        int right = panelLeft + panelWidth;
        int bottom = panelTop + panelHeight;

        extractor.fill(panelLeft, panelTop, right, bottom, 0xF0141A22);
        extractor.fill(panelLeft, panelTop, right, panelTop + 2, 0xFFD79A3B);
        extractor.fill(panelLeft, panelTop, panelLeft + 1, bottom, 0xFF394655);
        extractor.fill(right - 1, panelTop, right, bottom, 0xFF394655);
        extractor.fill(panelLeft, bottom - 1, right, bottom, 0xFF394655);

        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        extractor.text(this.font, Component.literal("标注假人").withStyle(ChatFormatting.GOLD),
                panelLeft + 18, panelTop + 16, 0xFFFFD27A);
        extractor.text(this.font, Component.literal(botName),
                panelLeft + 18, panelTop + 34, 0xFF7CD7E8);
        extractor.text(this.font,
                Component.literal("仅保存在本机 STAHelp 配置中；空内容表示无标注。"),
                panelLeft + 18, panelTop + 80, 0xFF8E9AAA);
    }

    @Override
    public void onClose() {
        returnToManagement();
    }
}
