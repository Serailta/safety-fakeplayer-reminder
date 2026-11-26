package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 卡片式假人管理页。
 *
 * <p>每张卡片两行：第一行星标、名字、备注；第二行上线、停止、下线、召唤。
 * 收藏假人通过星标按钮切换，收藏卡片离线也固定显示。</p>
 */
final class FakePlayerManagementScreen extends Screen {
    private static final int PANEL_WIDTH = 470;
    private static final int PANEL_HEIGHT = 352;
    private static final int MAX_VISIBLE_CARDS = 6;
    private static final int CARD_BASE_HEIGHT = 48;
    private static final int FAVORITE_ROW_HEIGHT = 18;
    private static final int CARD_GAP = 2;
    private static final int MAX_FAVORITE_ACTIONS = 8;
    private static final int TAG_X_OFFSET = 134;
    private static final String[] CARD_ACTIONS =
            {"上线", "停止", "下线", "召唤", "动作", "收藏动作"};
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");
    private static final int CARD_GOLD = 0xFFE5B85C;
    private static final int CARD_LIGHT_BLUE = 0xFF7FD4FF;
    private static final int CARD_GOLD_TINT = 0x2A3A2E14;
    private static final int CARD_BLUE_TINT = 0x2A132E3E;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int listLeft;
    private int listRight;
    private int cardsTop;
    private int cardsBottom;

    private String query = "";
    private Filter filter = Filter.ALL;
    private int page;

    private EditBox searchBox;
    private Button filterAllButton;
    private Button filterOwnButton;
    private Button filterFavoriteButton;
    private Button prevButton;
    private Button nextButton;
    private Button killAllButton;
    private Button refreshButton;
    private Button closeButton;
    private Button settingsButton;
    private Button[][] cardButtons = new Button[MAX_VISIBLE_CARDS][CARD_ACTIONS.length];
    private Button[] favoriteButtons = new Button[MAX_VISIBLE_CARDS];
    private Button[] tagButtons = new Button[MAX_VISIBLE_CARDS];
    private Button[][] favoriteActionButtons = new Button[MAX_VISIBLE_CARDS][MAX_FAVORITE_ACTIONS];
    private Button[][] favoriteRemoveButtons = new Button[MAX_VISIBLE_CARDS][MAX_FAVORITE_ACTIONS];
    private static FakePlayerManagementScreen current;

    FakePlayerManagementScreen() {
        super(Component.literal("STAHelp 假人管理"));
    }

    @Override
    protected void init() {
        current = this;
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        listLeft = panelLeft + 10;
        listRight = panelLeft + panelWidth - 10;
        cardsTop = panelTop + 82;
        cardsBottom = panelTop + panelHeight - 38;

        int toolbarY = panelTop + 56;
        searchBox = new EditBox(this.font, listLeft, toolbarY, 120, 18,
                Component.literal("搜索假人"));
        searchBox.setMaxLength(32);
        searchBox.setHint(Component.literal("搜索名字 / 备注…"));
        searchBox.setResponder(value -> {
            query = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
            page = 0;
            refreshCardButtons();
        });
        addRenderableWidget(searchBox);

        int filterX = listLeft + 126;
        filterAllButton = filterButton(Filter.ALL, "全部假人", filterX, toolbarY);
        filterOwnButton = filterButton(Filter.OWNED, "我召唤的", filterX + 70, toolbarY);
        filterFavoriteButton = filterButton(Filter.FAVORITES, "收藏假人", filterX + 140, toolbarY);

        prevButton = Button.builder(Component.literal("‹"), button -> {
            if (page > 0) {
                page--;
                refreshCardButtons();
            }
        }).bounds(listRight - 66, toolbarY, 20, 22).build();
        addRenderableWidget(prevButton);

        nextButton = Button.builder(Component.literal("›"), button -> {
            page++;
            refreshCardButtons();
        }).bounds(listRight - 42, toolbarY, 20, 22).build();
        addRenderableWidget(nextButton);

        settingsButton = Button.builder(Component.literal("⚙"), button -> openSettings())
                .bounds(listRight - 26, panelTop + 6, 24, 24).build();
        addRenderableWidget(settingsButton);

        addRenderableWidget(Button.builder(Component.literal("假人任务"), button ->
                        this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen(this)))
                .bounds(listRight - 102, panelTop + 7, 74, 22).build());

        int footerY = panelTop + panelHeight - 30;
        killAllButton = Button.builder(Component.literal("全部下线"), button ->
                        this.minecraft.setScreenAndShow(new ConfirmKillAllScreen(this)))
                .bounds(listLeft, footerY, 74, 22).build();
        addRenderableWidget(killAllButton);

        refreshButton = Button.builder(Component.literal("刷新"), button -> tick())
                .bounds(listLeft + 80, footerY, 54, 22).build();
        addRenderableWidget(refreshButton);

        addRenderableWidget(Button.builder(Component.literal("管理"), button ->
                        this.minecraft.setScreenAndShow(new FakePlayerCardManageScreen(this)))
                .bounds(listLeft + 158, footerY, 46, 22).build());

        addRenderableWidget(Button.builder(Component.literal("服务器检查"), button -> {
            if (this.minecraft != null) {
                SafetyFakeplayerReminder.sendChat(this.minecraft,
                        Component.literal("[假人管理] 正在执行服务器性能检查（worldtest）…")
                                .withStyle(ChatFormatting.YELLOW));
                ServuxWorldtest.request(this.minecraft);
                // 体检结果会进入聊天栏；先关闭管理页，避免界面挡住反馈。
                this.minecraft.setScreenAndShow(null);
            }
        }).bounds(listLeft + 204, footerY, 90, 22).build());

        addRenderableWidget(Button.builder(Component.literal("客户端检查"), button -> {
            if (this.minecraft != null) {
                PerformanceSnapshot snapshot = PerformanceTest.latestSnapshot();
                if (snapshot == null) {
                    snapshot = PerformanceSnapshot.collect(this.minecraft);
                }
                this.minecraft.setScreenAndShow(new PerformanceScreen(snapshot));
            }
        }).bounds(listLeft + 298, footerY, 90, 22).build());

        closeButton = Button.builder(Component.literal("关闭"), button -> onClose())
                .bounds(listRight - 54, footerY, 54, 22).build();
        addRenderableWidget(closeButton);

        cardButtons = new Button[MAX_VISIBLE_CARDS][CARD_ACTIONS.length];
        for (int row = 0; row < MAX_VISIBLE_CARDS; row++) {
            for (int action = 0; action < CARD_ACTIONS.length; action++) {
                final int rowIndex = row;
                final int actionIndex = action;
                int x = listLeft + 8 + action * 46;
                int y = cardsTop + 26;
                Button button = Button.builder(Component.literal(CARD_ACTIONS[action]),
                                b -> runCardAction(rowIndex, actionIndex))
                        .bounds(x, y, 44, 22).build();
                cardButtons[row][action] = button;
                addRenderableWidget(button);
            }
        }

        // 星标和备注也必须是真正的控件：只靠 mouseClicked 的坐标判断在部分分辨率/窗口缩放下不可靠。
        favoriteButtons = new Button[MAX_VISIBLE_CARDS];
        tagButtons = new Button[MAX_VISIBLE_CARDS];
        for (int row = 0; row < MAX_VISIBLE_CARDS; row++) {
            final int rowIndex = row;
            favoriteButtons[row] = Button.builder(Component.literal("☆"),
                            b -> toggleFavorite(rowIndex))
                    .bounds(listLeft + 2, cardsTop + 3, 18, 22).build();
            addRenderableWidget(favoriteButtons[row]);

            tagButtons[row] = Button.builder(Component.literal("备注"),
                            b -> openTag(rowIndex))
                    .bounds(listLeft + TAG_X_OFFSET, cardsTop + 3, 38, 22).build();
            addRenderableWidget(tagButtons[row]);
        }

        favoriteActionButtons = new Button[MAX_VISIBLE_CARDS][MAX_FAVORITE_ACTIONS];
        favoriteRemoveButtons = new Button[MAX_VISIBLE_CARDS][MAX_FAVORITE_ACTIONS];
        for (int row = 0; row < MAX_VISIBLE_CARDS; row++) {
            for (int action = 0; action < MAX_FAVORITE_ACTIONS; action++) {
                final int rowIndex = row;
                final int actionIndex = action;
                favoriteRemoveButtons[row][action] = Button.builder(Component.literal("x"),
                                b -> removeFavoriteAction(rowIndex, actionIndex))
                        .bounds(listLeft + 2, cardsTop, 16, 18).build();
                addRenderableWidget(favoriteRemoveButtons[row][action]);
                favoriteActionButtons[row][action] = Button.builder(Component.literal("执行"),
                                b -> runFavoriteAction(rowIndex, actionIndex))
                        .bounds(listRight - 46, cardsTop, 42, 18).build();
                addRenderableWidget(favoriteActionButtons[row][action]);
            }
        }
        updateFilterButtons();
        refreshCardButtons();
    }

    /** 分享导入完成后刷新已打开的卡片，避免继续使用导入前的旧动作列表。 */
    static void refreshCurrentAfterImport() {
        if (current != null) {
            current.refreshAfterImport();
        }
    }

    private void refreshAfterImport() {
        page = Math.min(page, Math.max(0, pages().size() - 1));
        refreshCardButtons();
    }

    /** 把每张卡片第二行做成真正的按钮，而不是只画文字。 */
    private void refreshCardButtons() {
        List<Card> cards = pageCards();
        for (int row = 0; row < MAX_VISIBLE_CARDS; row++) {
            boolean hasCard = row < cards.size();
            int cardTop = cardTop(cards, row);
            for (int action = 0; action < CARD_ACTIONS.length; action++) {
                Button button = cardButtons[row][action];
                if (button == null) {
                    continue;
                }
                button.visible = hasCard;
                if (!hasCard) {
                    continue;
                }
                Card card = cards.get(row);
                button.setY(cardTop + 24);
                button.active = switch (action) {
                    case 0 -> !card.online;
                    case 1, 2 -> card.online;
                    default -> true;
                };
            }
            if (favoriteButtons[row] != null) {
                favoriteButtons[row].visible = hasCard;
                tagButtons[row].visible = hasCard;
                favoriteButtons[row].setY(cardTop + 3);
                tagButtons[row].setY(cardTop + 3);
                if (hasCard) {
                    Card card = cards.get(row);
                    favoriteButtons[row].setMessage(Component.literal(card.favorite ? "★" : "☆"));
                    tagButtons[row].setMessage(Component.literal("备注"));
                }
            }

            for (int action = 0; action < MAX_FAVORITE_ACTIONS; action++) {
                Button button = favoriteActionButtons[row][action];
                Button remove = favoriteRemoveButtons[row][action];
                if (button == null || remove == null) {
                    continue;
                }
                boolean shown = hasCard && action < cards.get(row).actions.size();
                button.visible = shown;
                remove.visible = shown;
                if (shown) {
                    int rowY = cardTop + CARD_BASE_HEIGHT + action * FAVORITE_ROW_HEIGHT + 2;
                    button.setY(rowY);
                    remove.setY(rowY);
                }
            }
        }
    }

    private int cardHeight(Card card) {
        return CARD_BASE_HEIGHT + card.actions.size() * FAVORITE_ROW_HEIGHT;
    }

    private int cardTop(List<Card> cards, int row) {
        int top = cardsTop;
        for (int i = 0; i < row && i < cards.size(); i++) {
            top += cardHeight(cards.get(i)) + CARD_GAP;
        }
        return top;
    }

    private Card cardAt(int row) {
        List<Card> cards = pageCards();
        return row < 0 || row >= cards.size() ? null : cards.get(row);
    }

    private void toggleFavorite(int row) {
        Card card = cardAt(row);
        if (card == null) {
            return;
        }
        FakePlayerMenu.toggleFavorite(card.name);
        refreshCardButtons();
    }

    private void openTag(int row) {
        Card card = cardAt(row);
        if (card != null && this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTagScreen(card.name, this));
        }
    }

    private void runCardAction(int row, int action) {
        List<Card> cards = pageCards();
        if (row < 0 || row >= cards.size()) {
            return;
        }
        Card card = cards.get(row);
        switch (action) {
            case 0 -> {
                if (!card.online) {
                    FakePlayerMenu.spawn(this.minecraft, card.name);
                }
            }
            case 1 -> {
                if (card.online) {
                    FakePlayerMenu.queueStop(this.minecraft, List.of(card.name));
                }
            }
            case 2 -> {
                if (card.online) {
                    FakePlayerMenu.queueKill(this.minecraft, List.of(card.name));
                }
            }
            case 3 -> FakePlayerMenu.summonToSelf(this.minecraft, card.name);
            case 4 -> this.minecraft.setScreenAndShow(new FakePlayerActionScreen(card.name, this));
            case 5 -> this.minecraft.setScreenAndShow(new FakePlayerActionScreen(card.name, this, true));
            default -> {
            }
        }
    }

    private void runFavoriteAction(int row, int actionIndex) {
        Card card = cardAt(row);
        if (card == null || actionIndex < 0 || actionIndex >= card.actions.size()) {
            return;
        }
        FakePlayerMenu.executeFavoriteAction(this.minecraft, card.name, card.actions.get(actionIndex));
    }

    private void removeFavoriteAction(int row, int actionIndex) {
        Card card = cardAt(row);
        if (card == null) {
            return;
        }
        if (FakePlayerMenu.removeFavoriteAction(card.name, actionIndex)) {
            refreshCardButtons();
        }
    }

    private void openSettings() {
        if (this.minecraft == null) {
            return;
        }
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("malilib")) {
            try {
                this.minecraft.setScreenAndShow(new MaLiLibConfigScreen());
                return;
            } catch (Throwable ignored) {
                // 某些 MaLiLib 小版本需要注册页上下文，失败时退回内置配置页。
            }
        }
        this.minecraft.setScreenAndShow(new SafetyConfigScreen(this));
    }


    private Button filterButton(Filter target, String label, int x, int y) {
        Button button = Button.builder(Component.literal(label), b -> {
            filter = target;
            page = 0;
            updateFilterButtons();
            refreshCardButtons();
        }).bounds(x, y, 68, 22).build();
        addRenderableWidget(button);
        return button;
    }

    private void updateFilterButtons() {
        filterAllButton.setMessage(filterMessage(Filter.ALL, "全部假人"));
        filterOwnButton.setMessage(filterMessage(Filter.OWNED, "我召唤的"));
        filterFavoriteButton.setMessage(filterMessage(Filter.FAVORITES, "收藏假人"));
    }

    private Component filterMessage(Filter target, String label) {
        return Component.literal((filter == target ? "▶ " : "") + label);
    }

    /** 三个视图各自独立取数：收藏视图即使离线也固定显示。 */
    private List<Card> baseCards() {
        List<Card> result = new ArrayList<>();
        Map<String, Card> seen = new LinkedHashMap<>();
        if (filter != Filter.FAVORITES) {
            for (String name : FakePlayerMenu.onlineBots(this.minecraft)) {
                if (filter == Filter.ALL || FakePlayerMenu.isOwned(name)) {
                    addCard(result, seen, name, FakePlayerMenu.isFavorite(name));
                }
            }
        }
        if (filter == Filter.FAVORITES) {
            for (String name : FakePlayerMenu.favorites(this.minecraft)) {
                addCard(result, seen, name, true);
            }
        }
        return result;
    }

    private void addCard(List<Card> result, Map<String, Card> seen, String name, boolean favorite) {
        if (name == null || name.isBlank()) {
            return;
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (seen.containsKey(key)) {
            return;
        }
        boolean online = FakePlayerMenu.isOnline(this.minecraft, name);
        Card card = new Card(name, favorite, online, FakePlayerMenu.isOwned(name),
                FakePlayerMenu.tagOf(name), FakePlayerMenu.requestedName(name),
                FakePlayerMenu.favoriteActions(name));
        seen.put(key, card);
        result.add(card);
    }

    private List<Card> visibleCards() {
        List<Card> result = new ArrayList<>();
        for (Card card : baseCards()) {
            if (!query.isEmpty()) {
                String haystack = (card.name + " " + card.tag + " " + card.requested).toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) {
                    continue;
                }
            }
            result.add(card);
        }
        return result;
    }

    /**
     * 收藏动作会让卡片变高，因此不能再用固定条数分页；按可用高度动态装箱。
     */
    private List<List<Card>> pages() {
        List<Card> visible = visibleCards();
        List<List<Card>> pages = new ArrayList<>();
        int available = Math.max(CARD_BASE_HEIGHT, cardsBottom - cardsTop);
        int index = 0;
        while (index < visible.size()) {
            List<Card> current = new ArrayList<>();
            int used = 0;
            while (index < visible.size()) {
                Card card = visible.get(index);
                int height = cardHeight(card);
                if (!current.isEmpty() && used + height + CARD_GAP > available) {
                    break;
                }
                current.add(card);
                used += height + CARD_GAP;
                index++;
            }
            pages.add(current);
        }
        if (pages.isEmpty()) {
            pages.add(List.of());
        }
        return pages;
    }

    private List<Card> pageCards() {
        List<List<Card>> pages = pages();
        int safePage = Math.max(0, Math.min(page, pages.size() - 1));
        return pages.get(safePage);
    }

    private int pageCount() {
        return pages().size();
    }

    @Override
    public void tick() {
        super.tick();
        int pages = pageCount();
        if (page >= pages) {
            page = pages - 1;
        }
        if (page < 0) {
            page = 0;
        }
        updateFilterButtons();
        prevButton.active = page > 0;
        nextButton.active = page + 1 < pages;
        killAllButton.active = !FakePlayerMenu.onlineBots(this.minecraft).isEmpty();
        refreshCardButtons();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // 所有可点击区域都注册成了真正的控件，由 Screen 统一分发。
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                   float partialTick) {
        int right = panelLeft + panelWidth;
        int bottom = panelTop + panelHeight;

        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                panelLeft, panelTop, panelWidth, panelHeight);
        extractor.fill(panelLeft + 8, panelTop + 40, right - 8, panelTop + 41, 0x50808080);

        List<Card> cards = pageCards();
        if (cards.isEmpty()) {
            extractor.fill(listLeft, cardsTop, listRight, cardsBottom, 0x30000000);
        } else {
            for (int i = 0; i < cards.size(); i++) {
                Card card = cards.get(i);
                int cardTop = cardTop(cards, i);
                int height = cardHeight(card);
                boolean hovered = mouseX >= listLeft && mouseX <= listRight
                        && mouseY >= cardTop && mouseY < cardTop + height;
                boolean gold = (page * MAX_VISIBLE_CARDS + i) % 2 == 0;
                int accent = gold ? CARD_GOLD : CARD_LIGHT_BLUE;
                int tint = gold ? CARD_GOLD_TINT : CARD_BLUE_TINT;
                extractor.fill(listLeft, cardTop, listRight, cardTop + height,
                        hovered ? 0x505A5A5A : tint);
                extractor.fill(listLeft, cardTop, listLeft + 3, cardTop + height, accent);
            }
        }

        // 先画卡片背景，再让 super 绘制真正的按钮，最后补文字，按钮才可见且可点。
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        int onlineCount = FakePlayerMenu.onlineBots(this.minecraft).size();
        int favoriteCount = FakePlayerMenu.favorites(this.minecraft).size();

        extractor.text(this.font, Component.literal("假人管理").withStyle(ChatFormatting.WHITE),
                panelLeft + 14, panelTop + 10, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("STAHelp · Fake Player Control"),
                panelLeft + 14, panelTop + 26, 0xFFA0A0A0);

        extractor.text(this.font,
                Component.literal("在线 " + onlineCount + "   收藏 " + favoriteCount
                        + "   当前 " + baseCards().size()),
                panelLeft + panelWidth - 304, panelTop + 14, 0xFFC0C0C0);

        extractor.text(this.font, Component.literal("点击星标收藏；收藏卡片离线也固定显示；召唤 = kill 后 spawn 到身边。"),
                listLeft, panelTop + 43, 0xFFA0A0A0);

        extractor.text(this.font, Component.literal((page + 1) + " / " + pageCount()),
                listRight - 112, panelTop + 61, 0xFFA0A0A0);

        if (cards.isEmpty()) {
            extractor.text(this.font, Component.literal("没有匹配的假人；点击星标即可收藏。"),
                    listLeft + 12, cardsTop + 18, 0xFFA0A0A0);
        } else {
            for (int i = 0; i < cards.size(); i++) {
                Card card = cards.get(i);
                int cardTop = cardTop(cards, i);
                boolean hovered = mouseX >= listLeft && mouseX <= listRight
                        && mouseY >= cardTop && mouseY < cardTop + cardHeight(card);
                boolean gold = (page * MAX_VISIBLE_CARDS + i) % 2 == 0;
                drawCard(extractor, card, cardTop, hovered,
                        gold ? CARD_GOLD : CARD_LIGHT_BLUE);
            }
        }
    }

    private void drawCard(GuiGraphicsExtractor extractor, Card card, int cardTop, boolean hovered,
                          int accent) {
        int nameColor = card.online ? 0xFFFFFFFF : 0xFF808080;

        String shownName = card.name;
        while (this.font.width(shownName) > 118 && shownName.length() > 4) {
            shownName = shownName.substring(0, shownName.length() - 2) + "…";
        }
        extractor.text(this.font, Component.literal(shownName),
                listLeft + 24, cardTop + 5, nameColor);

        int tagX = listLeft + TAG_X_OFFSET + 46;
        String tag = card.tag == null ? "" : card.tag;
        if (tag.isEmpty()) {
            tag = hovered ? "点击添加备注" : "无备注";
        }
        int tagLimit = Math.max(48, listRight - tagX - 86);
        while (this.font.width(tag) > tagLimit && tag.length() > 3) {
            tag = tag.substring(0, tag.length() - 2) + "…";
        }
        extractor.text(this.font, Component.literal(tag), tagX, cardTop + 6,
                card.tag == null || card.tag.isEmpty() ? 0xFF697586 : accent);

        String badge = card.owned ? "我召唤" : "服务器";
        int badgeX = listRight - 82;
        int statusX = listRight - 38;
        extractor.text(this.font, Component.literal(badge), badgeX, cardTop + 6, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal(card.online ? "在线" : "离线"),
                statusX, cardTop + 6, card.online ? 0xFF55FF55 : 0xFF808080);

        for (int i = 0; i < card.actions.size(); i++) {
            int rowY = cardTop + CARD_BASE_HEIGHT + i * FAVORITE_ROW_HEIGHT;
            extractor.fill(listLeft + 20, rowY, listRight - 50, rowY + 1, 0x40808080);
            String command = card.actions.get(i);
            int maxWidth = Math.max(80, listRight - listLeft - 94);
            while (this.font.width(command) > maxWidth && command.length() > 4) {
                command = command.substring(0, command.length() - 2) + "…";
            }
            extractor.text(this.font, Component.literal("收藏 " + (i + 1) + "：" + command),
                    listLeft + 20, rowY + 4, accent);
        }
    }

    @Override
    public void onClose() {
        if (current == this) {
            current = null;
        }
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(null);
        }
    }

    private enum Filter {
        ALL,
        OWNED,
        FAVORITES
    }

    private record Card(String name, boolean favorite, boolean online, boolean owned,
                        String tag, String requested, List<String> actions) {
    }
}
