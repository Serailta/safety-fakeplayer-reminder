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

/** 同名收藏假人卡片分享的对比与合并选择。 */
final class CardImportConflictScreen extends Screen {
    private static final int PANEL_WIDTH = 620;
    private static final int PANEL_HEIGHT = 392;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final String target;
    private final String sender;
    private final String incomingNote;
    private final List<String> incomingSuffixes;
    private final String shareId;
    private List<String> localActions;
    private String localTag;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    CardImportConflictScreen(String target, String sender, String incomingNote,
                             List<String> incomingSuffixes, String shareId) {
        super(Component.literal("STAHelp 假人卡片同名"));
        this.target = target;
        this.sender = sender;
        this.incomingNote = incomingNote == null ? "" : incomingNote;
        this.incomingSuffixes = incomingSuffixes == null ? List.of() : List.copyOf(incomingSuffixes);
        this.shareId = shareId;
    }

    @Override
    protected void init() {
        localTag = FakePlayerMenu.tagOf(target);
        localActions = FakePlayerMenu.favoriteActions(target);
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        int y = panelTop + panelHeight - 40;

        addRenderableWidget(Button.builder(Component.literal("保留本地"), b -> {
                    closeAndReturn();
                }).bounds(panelLeft + 20, y, 96, 22).build());
        addRenderableWidget(Button.builder(Component.literal("保留接收"), b -> {
                    FakePlayerMenu.addFavorite(target);
                    FakePlayerMenu.setTag(target, incomingNote);
                    FakePlayerMenu.replaceFavoriteActions(target, incomingCommands());
                    closeAndReturn();
                }).bounds(panelLeft + 124, y, 96, 22).build());
        addRenderableWidget(Button.builder(Component.literal("同时保留"), b -> {
                    FakePlayerMenu.addFavorite(target);
                    String mergedTag = mergeTag(localTag, incomingNote);
                    FakePlayerMenu.setTag(target, mergedTag);
                    FakePlayerMenu.replaceFavoriteActions(target, mergeActions());
                    closeAndReturn();
                }).bounds(panelLeft + 228, y, 96, 22).build());
        addRenderableWidget(Button.builder(Component.literal("取消接收"), b -> {
                    closeAndReturn();
                }).bounds(panelLeft + panelWidth - 76, y, 60, 22).build());
    }

    private List<String> incomingCommands() {
        List<String> commands = new ArrayList<>();
        for (String suffix : incomingSuffixes) {
            if (suffix == null || suffix.isBlank()) {
                continue;
            }
            String clean = suffix.trim();
            if (clean.startsWith("/")) {
                clean = clean.substring(1).trim();
            }
            commands.add("player " + target + " " + clean);
        }
        return commands;
    }

    private List<String> mergeActions() {
        Set<String> merged = new LinkedHashSet<>(localActions);
        merged.addAll(incomingCommands());
        return new ArrayList<>(merged);
    }

    private String mergeTag(String local, String incomingNote) {
        String a = local == null ? "" : local.trim();
        String b = incomingNote == null ? "" : incomingNote.trim();
        if (a.isEmpty()) {
            return b;
        }
        if (b.isEmpty() || a.equalsIgnoreCase(b)) {
            return a;
        }
        String merged = a + " / " + b;
        return merged.length() > 64 ? merged.substring(0, 64) : merged;
    }

    private void closeAndReturn() {
        ShareChatHandler.discard(shareId);
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerCardManageScreen(new FakePlayerManagementScreen()));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("已收藏同名假人卡片").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("分享来自 " + (sender == null ? "?" : sender)
                                + " · 对比备注与收藏动作后选择。")
                        .withStyle(ChatFormatting.GRAY), panelLeft + 16, panelTop + 28, 0xFF9AA7B4);
        int left = panelLeft + 18;
        int right = panelLeft + panelWidth / 2 + 8;
        drawCard(extractor, left, panelTop + 52, "本地卡片", target, localTag, localActions);
        drawCard(extractor, right, panelTop + 52, "接收卡片", target, incomingNote, incomingCommands());
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private void drawCard(GuiGraphicsExtractor extractor, int x, int y, String heading,
                          String name, String tag, List<String> actions) {
        int width = panelWidth / 2 - 42;
        extractor.text(this.font, Component.literal(heading).withStyle(ChatFormatting.GOLD),
                x, y, 0xFFFFD27A);
        int line = y + 18;
        drawFit(extractor, "假人：" + name, x, line, 0xFFD8E0E8, width);
        line += 14;
        drawFit(extractor, "备注：" + (tag == null || tag.isBlank() ? "无" : tag),
                x, line, 0xFFAEB8C4, width);
        line += 14;
        extractor.text(this.font, Component.literal("收藏动作（" + actions.size() + "）：")
                        .withStyle(ChatFormatting.GRAY), x, line, 0xFF8E9AA6);
        line += 13;
        for (int i = 0; i < actions.size() && i < 8; i++) {
            drawFit(extractor, "· " + actions.get(i), x + 8, line, 0xFFD6DEE8, width - 8);
            line += 11;
        }
        if (actions.isEmpty()) {
            drawFit(extractor, "· 无", x + 8, line, 0xFF7E8A96, width - 8);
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
        closeAndReturn();
    }
}
