package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 假人卡片批量管理：选择、合并分享、清除收藏和备注。 */
final class FakePlayerCardManageScreen extends Screen {
    private static final int PANEL_WIDTH = 460;
    private static final int PANEL_HEIGHT = 300;
    private static final int PAGE_SIZE = 7;
    private static final Identifier PANEL = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final Set<String> selected = new LinkedHashSet<>();
    private final List<Button> checkButtons = new ArrayList<>();
    private final List<String> cards = new ArrayList<>();
    private int page;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

    FakePlayerCardManageScreen(Screen parent) {
        super(Component.literal("STAHelp 卡片管理"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        left = (this.width - panelWidth) / 2;
        top = (this.height - panelHeight) / 2;
        rebuildCards();
        refreshCardWidgets();
    }

    private void rebuildCards() {
        cards.clear();
        cards.addAll(FakePlayerMenu.knownBots(this.minecraft));
        selected.removeIf(name -> cards.stream().noneMatch(name::equalsIgnoreCase));
        int pages = Math.max(1, (cards.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
    }

    private void refreshCardWidgets() {
        clearWidgets();
        checkButtons.clear();
        for (int row = 0; row < PAGE_SIZE; row++) {
            int index = page * PAGE_SIZE + row;
            if (index >= cards.size()) {
                break;
            }
            String name = cards.get(index);
            Button check = Button.builder(Component.literal(selected.contains(name) ? "[x]" : "[ ]"),
                            b -> toggle(name))
                    .bounds(left + 18, top + 48 + row * 24, 28, 22).build();
            checkButtons.add(check);
            addRenderableWidget(check);
        }
        int footer = top + panelHeight - 28;
        addRenderableWidget(Button.builder(Component.literal("分享"), b -> share())
                .bounds(left + 18, footer, 64, 22).build());
        addRenderableWidget(Button.builder(Component.literal("删除"), b -> delete())
                .bounds(left + 90, footer, 64, 22).build());
        addRenderableWidget(Button.builder(Component.literal("全选"), b -> {
            if (selected.size() == cards.size()) {
                selected.clear();
            } else {
                selected.addAll(cards);
            }
            refreshCardWidgets();
        }).bounds(left + 162, footer, 64, 22).build());
        addRenderableWidget(Button.builder(Component.literal("‹"), b -> {
                    page = Math.max(0, page - 1);
                    refreshCardWidgets();
                }).bounds(left + panelWidth - 132, footer, 22, 22).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b -> {
                    page = Math.min(Math.max(0, (cards.size() - 1) / PAGE_SIZE), page + 1);
                    refreshCardWidgets();
                }).bounds(left + panelWidth - 106, footer, 22, 22).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"), b ->
                        this.minecraft.setScreenAndShow(new FakePlayerManagementScreen()))
                .bounds(left + panelWidth - 76, footer, 58, 22).build());
    }

    private void toggle(String name) {
        if (!selected.remove(name)) {
            selected.add(name);
        }
        refreshCardWidgets();
    }

    private void share() {
        if (selected.isEmpty()) {
            SafetyFakeplayerReminder.sendChat(this.minecraft,
                    Component.literal("请先选择要分享的卡片。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (selected.size() == 1) {
            String name = selected.iterator().next();
            ShareChatHandler.share(this.minecraft, name, FakePlayerMenu.tagOf(name),
                    FakePlayerMenu.favoriteActions(name));
        } else {
            ShareChatHandler.shareMerged(this.minecraft, new ArrayList<>(selected));
        }
        this.minecraft.setScreenAndShow(parent);
    }

    private void delete() {
        if (selected.isEmpty()) {
            return;
        }
        this.minecraft.setScreenAndShow(new CardDeleteConfirmScreen(this, selected.size(), this::performDelete));
    }

    private void performDelete() {
        int cleared = 0;
        for (String name : selected) {
            if (FakePlayerMenu.removeFavorite(name)) {
                cleared++;
            }
            FakePlayerMenu.setTag(name, "");
        }
        SafetyFakeplayerReminder.sendChat(this.minecraft, Component.literal(
                        "已清除 " + cleared + " 个收藏，并清空所选卡片备注；未下线任何假人。")
                .withStyle(ChatFormatting.GREEN));
        selected.clear();
        rebuildCards();
        refreshCardWidgets();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL, left, top, panelWidth, panelHeight);
        extractor.text(this.font, Component.literal("卡片管理").withStyle(ChatFormatting.WHITE),
                left + 18, top + 14, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("在线 " + FakePlayerMenu.onlineBots(this.minecraft).size()
                        + "    收藏 " + FakePlayerMenu.favorites(this.minecraft).size()
                        + "    当前 " + cards.size()),
                left + panelWidth - 180, top + 16, 0xFFCFCFCF);
        extractor.text(this.font, Component.literal("选择卡片后可合并分享，或清除收藏/备注；不会下线假人。"),
                left + 18, top + 30, 0xFFA8A8A8);
        for (int row = 0; row < PAGE_SIZE; row++) {
            int index = page * PAGE_SIZE + row;
            if (index >= cards.size()) {
                break;
            }
            String name = cards.get(index);
            int y = top + 48 + row * 24;
            extractor.fill(left + 50, y - 2, left + panelWidth - 18, y + 18, 0x40101010);
            extractor.text(this.font, Component.literal(name), left + 54, y + 4,
                    FakePlayerMenu.isFavorite(name) ? 0xFFFFD27A : 0xFFE8E8E8);
            String tag = FakePlayerMenu.tagOf(name);
            if (!tag.isBlank() && !name.equalsIgnoreCase("bot_zhenzhuR")) {
                extractor.text(this.font, Component.literal(tag), left + 220, y + 4, 0xFFA8C8E8);
            }
        }
        extractor.text(this.font, Component.literal((page + 1) + " / " + Math.max(1, (cards.size() + PAGE_SIZE - 1) / PAGE_SIZE)),
                left + panelWidth - 180, top + panelHeight - 48, 0xFFB0B0B0);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }
}
