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
import java.util.function.Consumer;

/**
 * 单个假人的动作面板：列出客户端可发送的 Carpet /player 子指令。
 *
 * <p>不需要玩家输入的值直接做成按钮；只有 at/坐标/槽位/角度等
 * 必须由玩家自行填写的参数才保留输入框。</p>
 */
final class FakePlayerActionScreen extends Screen {
    private static final int PANEL_WIDTH = 500;
    private static final int PANEL_HEIGHT = 300;
    private static final int PAGE_SIZE = 5;
    private static final int ROW_HEIGHT = 30;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private static final int LABEL_WIDTH = 118;
    private static final int EXECUTE_WIDTH = 42;
    private static final int GAP = 2;

    private static final List<ActionSpec> ACTIONS = List.of(
            new ActionSpec("上线", "spawn", "", List.of(), false, false),
            new ActionSpec("击杀", "kill", "", List.of(), false, false),
            new ActionSpec("停止所有动作", "stop", "", List.of(), false, false),
            new ActionSpec("使用物品", "use", "间隔 ticks（只填数字，如 20）",
                    List.of(new Option("一次", "once"), new Option("持续", "continuous")),
                    true, false, "interval", true),
            new ActionSpec("攻击", "attack", "间隔 ticks（只填数字，如 20）",
                    List.of(new Option("一次", "once"), new Option("持续", "continuous")),
                    true, false, "interval", true),
            new ActionSpec("跳跃", "jump", "间隔 ticks（只填数字，如 20）",
                    List.of(new Option("一次", "once"), new Option("持续", "continuous")),
                    true, false, "interval", true),
            new ActionSpec("丢弃手中物品", "drop", "槽位 0-40（只填数字）",
                    List.of(new Option("全部", "all"), new Option("主手", "mainhand"),
                            new Option("副手", "offhand")), true, false, "", true),
            new ActionSpec("丢弃整组物品", "dropStack", "槽位 0-40（只填数字）",
                    List.of(new Option("全部", "all"), new Option("主手", "mainhand"),
                            new Option("副手", "offhand")), true, false, "", true),
            new ActionSpec("交换双手", "swapHands", "间隔 ticks（只填数字，如 20）",
                    List.of(new Option("一次", "once"), new Option("持续", "continuous")),
                    true, false, "interval", true),
            new ActionSpec("切换快捷栏", "hotbar", "", numberOptions(), false, false),
            new ActionSpec("骑乘实体", "mount", "可选：anything", List.of(), true, false),
            new ActionSpec("下坐骑", "dismount", "", List.of(), false, false),
            new ActionSpec("潜行", "sneak", "", List.of(), false, false),
            new ActionSpec("取消潜行", "unsneak", "", List.of(), false, false),
            new ActionSpec("疾跑", "sprint", "", List.of(), false, false),
            new ActionSpec("取消疾跑", "unsprint", "", List.of(), false, false),
            new ActionSpec("看向方向", "look", "",
                    List.of(new Option("北", "north"), new Option("南", "south"),
                            new Option("东", "east"), new Option("西", "west"),
                            new Option("上", "up"), new Option("下", "down")), false, false),
            new ActionSpec("看向坐标", "look at", "x y z", List.of(), true, true),
            new ActionSpec("转向", "turn", "",
                    List.of(new Option("左", "left"), new Option("右", "right"),
                            new Option("后", "back")), false, false),
            new ActionSpec("转向角度", "turn", "yaw pitch", List.of(), true, true),
            new ActionSpec("移动", "move", "",
                    List.of(new Option("前", "forward"), new Option("后", "backward"),
                            new Option("左", "left"), new Option("右", "right")), false, false),
            new ActionSpec("停止移动", "stop", "", List.of(), false, false)
    );

    private final String botName;
    private final Screen parent;
    private final int page;
    private final boolean favoriteMode;
    private final Consumer<String> pickReceiver;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int listLeft;
    private int listRight;
    private int rowsTop;

    private final List<EditBox> editors = new ArrayList<>();
    private final List<Button> executeButtons = new ArrayList<>();
    private final List<List<Button>> optionButtons = new ArrayList<>();
    private final List<ActionSpec> pageActions = new ArrayList<>();
    private Button prevButton;
    private Button nextButton;

    FakePlayerActionScreen(String botName, Screen parent) {
        this(botName, parent, 0, false, null);
    }

    FakePlayerActionScreen(String botName, Screen parent, boolean favoriteMode) {
        this(botName, parent, 0, favoriteMode, null);
    }

    FakePlayerActionScreen(Screen parent, Consumer<String> pickReceiver) {
        this(null, parent, 0, false, pickReceiver);
    }

    private FakePlayerActionScreen(String botName, Screen parent, int page,
                                   boolean favoriteMode, Consumer<String> pickReceiver) {
        super(Component.literal(pickReceiver != null ? "STAHelp 选择任务动作"
                : favoriteMode ? "STAHelp 收藏动作" : "STAHelp 假人动作"));
        this.botName = botName;
        this.parent = parent;
        this.page = page;
        this.favoriteMode = favoriteMode;
        this.pickReceiver = pickReceiver;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        listLeft = panelLeft + 12;
        listRight = panelLeft + panelWidth - 12;
        rowsTop = panelTop + 58;

        pageActions.clear();
        int from = Math.min(ACTIONS.size(), page * PAGE_SIZE);
        int to = Math.min(ACTIONS.size(), from + PAGE_SIZE);
        pageActions.addAll(ACTIONS.subList(from, to));

        int controlsX = listLeft + LABEL_WIDTH;
        for (int i = 0; i < pageActions.size(); i++) {
            final int row = i;
            ActionSpec spec = pageActions.get(i);
            int rowY = rowsTop + row * ROW_HEIGHT;

            List<Button> options = new ArrayList<>();
            int optionCount = spec.fixed.size();
            int reserve = spec.custom ? EXECUTE_WIDTH + 8 + 72 : (optionCount > 0 ? 0 : EXECUTE_WIDTH + 4);
            int available = listRight - controlsX - reserve;
            int optionWidth = optionCount == 0 ? 0
                    : Math.max(26, Math.min(54, (available - (optionCount - 1) * GAP) / optionCount));
            int x = controlsX;
            for (Option option : spec.fixed) {
                String prefix = favoriteMode ? "收藏 " : pickReceiver != null ? "加入 " : "";
                Button button = Button.builder(Component.literal(prefix + option.label()),
                                b -> execute(row, option.param(), false))
                        .bounds(x, rowY + 4, optionWidth, 22).build();
                addRenderableWidget(button);
                options.add(button);
                x += optionWidth + GAP;
            }
            optionButtons.add(options);

            EditBox editor = null;
            Button executeButton = null;
            if (isSpawn(spec)) {
                executeButton = Button.builder(Component.literal("参数..."), b -> openSpawnDialog())
                        .bounds(controlsX, rowY + 4, 70, 22).build();
                addRenderableWidget(executeButton);
            } else if (spec.custom) {
                int fieldX = optionCount == 0 ? controlsX : x + 4;
                int fieldWidth = Math.max(70, listRight - EXECUTE_WIDTH - 6 - fieldX);
                editor = new EditBox(this.font, fieldX, rowY + 4, fieldWidth, 18,
                        Component.literal(spec.hint));
                editor.setMaxLength(120);
                editor.setHint(Component.literal(spec.hint));
                addRenderableWidget(editor);
                executeButton = Button.builder(Component.literal(actionLabel()),
                                b -> execute(row, editors.get(row).getValue(), true))
                        .bounds(listRight - EXECUTE_WIDTH, rowY + 3, EXECUTE_WIDTH, 22).build();
                addRenderableWidget(executeButton);
            } else if (optionCount == 0) {
                executeButton = Button.builder(Component.literal(actionLabel()), b -> execute(row, "", false))
                        .bounds(listRight - EXECUTE_WIDTH, rowY + 3, EXECUTE_WIDTH, 22).build();
                addRenderableWidget(executeButton);
            }
            editors.add(editor);
            executeButtons.add(executeButton);
        }

        int footerY = panelTop + panelHeight - 26;
        prevButton = Button.builder(Component.literal("‹ 上一页"), button ->
                        this.minecraft.setScreenAndShow(new FakePlayerActionScreen(botName, parent, page - 1, favoriteMode, pickReceiver)))
                .bounds(listLeft, footerY, 72, 22).build();
        prevButton.active = page > 0;
        addRenderableWidget(prevButton);

        nextButton = Button.builder(Component.literal("下一页 ›"), button ->
                        this.minecraft.setScreenAndShow(new FakePlayerActionScreen(botName, parent, page + 1, favoriteMode, pickReceiver)))
                .bounds(listLeft + 78, footerY, 72, 22).build();
        nextButton.active = (page + 1) * PAGE_SIZE < ACTIONS.size();
        addRenderableWidget(nextButton);

        Button back = Button.builder(Component.literal("返回假人列表"), button ->
                        this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerManagementScreen()))
                .bounds(listRight - 98, footerY, 98, 22).build();
        addRenderableWidget(back);
    }

    private void execute(int row, String rawParam, boolean customParam) {
        if (this.minecraft == null || row < 0 || row >= pageActions.size()) {
            return;
        }
        if (pickReceiver == null && (this.minecraft.player == null || this.minecraft.player.connection == null)) {
            return;
        }
        ActionSpec spec = pageActions.get(row);
        String param = rawParam == null ? "" : rawParam.trim();
        if (isSpawn(spec)) {
            openSpawnDialog();
            return;
        }
        if (param.isEmpty() && spec.required) {
            if (this.minecraft.gui != null) {
                this.minecraft.gui.chatListener().handleSystemMessage(
                        Component.literal("请先填写参数：" + spec.hint), false);
            }
            return;
        }
        if (customParam && !param.isEmpty() && spec.numericOnly && !param.matches("\\d+")) {
            if (this.minecraft.gui != null) {
                this.minecraft.gui.chatListener().handleSystemMessage(
                        Component.literal("这里只需要填写数字：" + spec.hint), false);
            }
            return;
        }
        String command = pickReceiver != null ? spec.command : "player " + botName + " " + spec.command;
        if (!param.isEmpty()) {
            if (customParam && !spec.customPrefix.isEmpty()) {
                command += " " + spec.customPrefix + " " + param;
            } else {
                command += " " + param;
            }
        }
        sendOrRecord(command);
    }

    private void sendOrRecord(String command) {
        if (pickReceiver != null) {
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(parent);
            }
            pickReceiver.accept(command);
            return;
        }
        if (favoriteMode) {
            boolean added = FakePlayerMenu.addFavoriteAction(botName, command);
            if (this.minecraft.gui != null) {
                this.minecraft.gui.chatListener().handleSystemMessage(
                        Component.literal(added ? "已收藏动作：" + command : "该动作已经收藏过：" + command)
                                .withStyle(added ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
            }
            return;
        }
        this.minecraft.player.connection.sendCommand(command);
        if (this.minecraft.gui != null) {
            this.minecraft.gui.chatListener().handleSystemMessage(
                    Component.literal("已发送：" + command).withStyle(ChatFormatting.GRAY), false);
        }
    }

    private String actionLabel() {
        return favoriteMode ? "收藏" : pickReceiver != null ? "加入" : "执行";
    }

    private void openSpawnDialog() {
        if (this.minecraft == null) {
            return;
        }
        this.minecraft.setScreenAndShow(new SpawnParamScreen(this, fragment -> {
            String command = pickReceiver != null ? fragment : "player " + botName + " " + fragment;
            sendOrRecord(command);
        }));
    }

    private static boolean isSpawn(ActionSpec spec) {
        return "spawn".equals(spec.command);
    }

    @Override
    public void tick() {
        super.tick();
        for (int i = 0; i < pageActions.size() && i < editors.size(); i++) {
            ActionSpec spec = pageActions.get(i);
            EditBox editor = editors.get(i);
            if (spec.numericOnly && editor != null) {
                String digits = editor.getValue().replaceAll("[^0-9]", "");
                if (!digits.equals(editor.getValue())) {
                    editor.setValue(digits);
                }
            }
        }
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

        // 行背景先画，避免盖住按钮和输入框。
        for (int i = 0; i < pageActions.size(); i++) {
            int rowY = rowsTop + i * ROW_HEIGHT;
            extractor.fill(listLeft, rowY, listRight, rowY + 24,
                    i % 2 == 0 ? 0x30000000 : 0x40000000);
        }

        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        extractor.text(this.font,
                Component.literal(pickReceiver != null ? "选择任务动作："
                        : favoriteMode ? "收藏动作：" : "假人动作：").withStyle(ChatFormatting.WHITE),
                listLeft, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal(pickReceiver != null ? "选择后加入任务" : botName),
                listLeft + 60, panelTop + 12, 0xFFFFD24A);
        extractor.text(this.font,
                Component.literal(pickReceiver != null
                                ? "点按钮把动作加入任务；上线会先打开参数编辑器，不会跳过参数层级。"
                                : favoriteMode
                                ? "收藏模式：点参数/收藏按钮记录指令，不会执行；返回管理页后可一键执行。"
                                : "固定参数直接点按钮；输入框只填玩家自设的值（间隔数字、坐标、槽位、角度）"),
                listLeft, panelTop + 27, 0xFFA0A0A0);

        extractor.text(this.font, Component.literal("动作"), listLeft + 4, rowsTop - 15, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("固定参数按钮 / 自设参数"),
                listLeft + LABEL_WIDTH, rowsTop - 15, 0xFFA0A0A0);

        for (int i = 0; i < pageActions.size(); i++) {
            ActionSpec spec = pageActions.get(i);
            int rowY = rowsTop + i * ROW_HEIGHT;
            extractor.text(this.font, Component.literal(spec.label), listLeft + 4, rowY + 3, 0xFFD8E0E8);
            extractor.text(this.font, Component.literal("/" + spec.command), listLeft + 4, rowY + 13,
                    0xFF697586);
        }

        extractor.text(this.font, Component.literal((page + 1) + " / " + pageCount()),
                listRight - 190, panelTop + panelHeight - 20, 0xFF7E8C9C);
    }

    private int pageCount() {
        return Math.max(1, (ACTIONS.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerManagementScreen());
        }
    }

    private static List<Option> numberOptions() {
        List<Option> options = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            options.add(new Option(String.valueOf(i), String.valueOf(i)));
        }
        return List.copyOf(options);
    }

    private record Option(String label, String param) {
    }

    private record ActionSpec(String label, String command, String hint,
                              List<Option> fixed, boolean custom, boolean required,
                              String customPrefix, boolean numericOnly) {
        private ActionSpec(String label, String command, String hint,
                           List<Option> fixed, boolean custom, boolean required) {
            this(label, command, hint, fixed, custom, required, "", false);
        }
    }
}
