package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** 收藏假人选择界面：列出在线与已知离线假人，可逐项勾选/取消收藏。 */
final class FakePlayerFavoriteScreen extends Screen {
    private static final int PANEL_WIDTH = 400;
    private static final int PANEL_HEIGHT = 300;
    private static final int PAGE_SIZE = 8;
    private static final int ROW_HEIGHT = 22;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final Screen parent;
    private final Consumer<String> pickConsumer;
    private final boolean pickMode;
    private final Button[] toggleButtons = new Button[PAGE_SIZE];
    private final Button[] upButtons = new Button[PAGE_SIZE];
    private final Button[] downButtons = new Button[PAGE_SIZE];
    private final List<String> visiblePage = new ArrayList<>();

    private String query = "";
    private int page;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int listLeft;
    private int listRight;
    private int rowsTop;
    private int footerY;
    private EditBox searchBox;
    private EditBox addBox;
    private Button prevButton;
    private Button nextButton;

    FakePlayerFavoriteScreen(Screen parent) {
        this(parent, null);
    }

    FakePlayerFavoriteScreen(Screen parent, Consumer<String> pickConsumer) {
        super(Component.literal(pickConsumer == null ? "STAHelp 收藏假人" : "STAHelp 选择收藏假人"));
        this.parent = parent;
        this.pickConsumer = pickConsumer;
        this.pickMode = pickConsumer != null;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        listLeft = panelLeft + 10;
        listRight = panelLeft + panelWidth - 10;
        rowsTop = panelTop + 76;
        footerY = panelTop + panelHeight - 26;

        searchBox = new EditBox(this.font, listLeft, panelTop + 40, 150, 18,
                Component.literal("搜索假人"));
        searchBox.setMaxLength(32);
        searchBox.setHint(Component.literal("搜索名字…"));
        searchBox.setValue(query);
        searchBox.setResponder(value -> {
            query = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
            page = 0;
            refreshRows();
        });
        addRenderableWidget(searchBox);

        for (int row = 0; row < PAGE_SIZE; row++) {
            final int rowIndex = row;
            int y = rowsTop + row * ROW_HEIGHT;
            toggleButtons[row] = Button.builder(Component.literal("☆"), b -> toggle(rowIndex))
                    .bounds(listRight - 108, y, 62, 22).build();
            addRenderableWidget(toggleButtons[row]);

            upButtons[row] = Button.builder(Component.literal("↑"), b -> move(rowIndex, -1))
                    .bounds(listRight - 42, y, 18, 22).build();
            addRenderableWidget(upButtons[row]);

            downButtons[row] = Button.builder(Component.literal("↓"), b -> move(rowIndex, 1))
                    .bounds(listRight - 22, y, 18, 22).build();
            addRenderableWidget(downButtons[row]);
        }

        if (!pickMode) {
            addBox = new EditBox(this.font, listLeft, footerY, 118, 18,
                    Component.literal("手动添加假人"));
            addBox.setMaxLength(32);
            addBox.setHint(Component.literal("输入离线假人名"));
            addRenderableWidget(addBox);

            Button add = Button.builder(Component.literal("加入"), b -> addManually())
                    .bounds(listLeft + 124, footerY, 40, 22).build();
            addRenderableWidget(add);
        }

        prevButton = Button.builder(Component.literal("‹"), b -> {
                    page--;
                    refreshRows();
                })
                .bounds(listRight - 190, footerY, 24, 22).build();
        addRenderableWidget(prevButton);

        nextButton = Button.builder(Component.literal("›"), b -> {
                    page++;
                    refreshRows();
                })
                .bounds(listRight - 162, footerY, 24, 22).build();
        addRenderableWidget(nextButton);

        Button back = Button.builder(Component.literal("返回"), b -> close())
                .bounds(listRight - 60, footerY, 60, 22).build();
        addRenderableWidget(back);

        refreshRows();
    }

    /** 收藏项按配置顺序排在前，方便 ↑/↓ 调整；其余按名字排序。 */
    private List<String> visibleNames() {
        List<String> result = new ArrayList<>();
        for (String name : FakePlayerMenu.favorites(this.minecraft)) {
            if (matches(name)) {
                result.add(name);
            }
        }
        if (pickMode) {
            return result;
        }
        for (String name : FakePlayerMenu.knownBots(this.minecraft)) {
            if (!FakePlayerMenu.isFavorite(name) && matches(name)) {
                result.add(name);
            }
        }
        return result;
    }

    private boolean matches(String name) {
        return name != null && (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query));
    }

    private void refreshRows() {
        // 搜索框的 responder 可能在控件全部创建前触发。
        if (toggleButtons[0] == null || prevButton == null || nextButton == null) {
            return;
        }
        List<String> names = visibleNames();
        int pages = Math.max(1, (names.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = Math.min(names.size(), page * PAGE_SIZE);
        int to = Math.min(names.size(), from + PAGE_SIZE);
        visiblePage.clear();
        visiblePage.addAll(names.subList(from, to));

        for (int row = 0; row < PAGE_SIZE; row++) {
            boolean shown = row < visiblePage.size();
            boolean favorite = shown && FakePlayerMenu.isFavorite(visiblePage.get(row));
            toggleButtons[row].visible = shown;
            upButtons[row].visible = favorite && !pickMode;
            downButtons[row].visible = favorite && !pickMode;
            if (!shown) {
                continue;
            }
            String name = visiblePage.get(row);
            toggleButtons[row].setMessage(Component.literal(pickMode ? "选择" : (favorite ? "★ 取消" : "☆ 收藏")));
            upButtons[row].active = favorite && canMove(name, -1);
            downButtons[row].active = favorite && canMove(name, 1);
        }
        prevButton.active = page > 0;
        nextButton.active = page + 1 < pages;
    }

    private boolean canMove(String name, int delta) {
        List<String> favorites = FakePlayerMenu.favorites(this.minecraft);
        int index = favorites.indexOf(name);
        return index >= 0 && index + delta >= 0 && index + delta < favorites.size();
    }

    private void toggle(int row) {
        String name = nameAt(row);
        if (name == null) {
            return;
        }
        if (pickMode) {
            pickConsumer.accept(name);
            return;
        }
        FakePlayerMenu.toggleFavorite(name);
        refreshRows();
    }

    private void move(int row, int delta) {
        String name = nameAt(row);
        if (name != null) {
            FakePlayerMenu.moveFavorite(name, delta);
            refreshRows();
        }
    }

    private void addManually() {
        if (pickMode) {
            return;
        }
        String name = addBox == null ? "" : addBox.getValue().trim();
        if (!name.isEmpty() && FakePlayerMenu.isBotName(name)) {
            FakePlayerMenu.addFavorite(name);
            addBox.setValue("");
            refreshRows();
        }
    }

    private String nameAt(int row) {
        return row >= 0 && row < visiblePage.size() ? visiblePage.get(row) : null;
    }

    private int pageCount() {
        return Math.max(1, (visibleNames().size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                panelLeft, panelTop, panelWidth, panelHeight);
        extractor.fill(panelLeft + 8, panelTop + 34, panelLeft + panelWidth - 8, panelTop + 35, 0x50808080);

        for (int row = 0; row < visiblePage.size(); row++) {
            int y = rowsTop + row * ROW_HEIGHT;
            extractor.fill(listLeft, y - 2, listRight, y + 18,
                    row % 2 == 0 ? 0x30000000 : 0x40000000);
            if (FakePlayerMenu.isFavorite(visiblePage.get(row))) {
                extractor.fill(listLeft, y - 2, listLeft + 2, y + 18, 0xFFFFD24A);
            }
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        extractor.text(this.font, Component.literal(pickMode ? "选择收藏假人" : "收藏假人").withStyle(ChatFormatting.WHITE),
                listLeft, panelTop + 11, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal(pickMode
                        ? "点击「选择」把该假人填入任务；仅列出收藏假人。"
                        : "★ 已收藏；包含离线假人，点击可勾选/取消。"),
                listLeft, panelTop + 25, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("假人名称"), listLeft + 3, panelTop + 64, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("状态"), listLeft + 180, panelTop + 64, 0xFFA0A0A0);

        if (visiblePage.isEmpty()) {
            extractor.text(this.font, Component.literal(pickMode
                            ? "收藏列表为空；请先在管理页收藏假人。"
                            : "没有匹配的假人；可在下方手动添加。"),
                    listLeft + 4, rowsTop + 4, 0xFFA0A0A0);
        }
        for (int row = 0; row < visiblePage.size(); row++) {
            String name = visiblePage.get(row);
            String shown = name;
            while (this.font.width(shown) > 168 && shown.length() > 4) {
                shown = shown.substring(0, shown.length() - 2) + "…";
            }
            int y = rowsTop + row * ROW_HEIGHT;
            extractor.text(this.font, Component.literal(shown), listLeft + 5, y + 3,
                    FakePlayerMenu.isFavorite(name) ? 0xFFFFD24A : 0xFFD8E0E8);
            boolean online = FakePlayerMenu.isOnline(this.minecraft, name);
            extractor.text(this.font, Component.literal(online ? "在线" : "离线"),
                    listLeft + 180, y + 3, online ? 0xFF55FF55 : 0xFF808080);
        }
        extractor.text(this.font, Component.literal((page + 1) + " / " + pageCount()),
                listRight - 190, footerY - 14, 0xFF7E8C9C);
    }

    private void close() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerManagementScreen());
        }
    }

    @Override
    public void onClose() {
        close();
    }
}
