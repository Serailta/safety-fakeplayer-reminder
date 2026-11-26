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

/** 新建/编辑单个假人任务的配置页。 */
final class FakePlayerTaskConfigScreen extends Screen {
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 420;
    private static final int PAGE_SIZE = 5;
    private static final int ROW_HEIGHT = 26;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final FakePlayerTask draft;
    private final Screen parent;
    private final boolean isNew;
    private int actionPage;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int left;
    private int right;
    private int rowsTop;
    private int actionButtonsY;
    private int pageSize = PAGE_SIZE;

    private EditBox nameBox;
    private EditBox botNameBox;
    private EditBox prefixBox;
    private EditBox countBox;
    private EditBox repeatBox;
    private EditBox uniformDelayBox;
    private final List<EditBox> commandEditors = new ArrayList<>();
    private final List<EditBox> delayEditors = new ArrayList<>();

    FakePlayerTaskConfigScreen(FakePlayerTask draft, Screen parent) {
        this(draft, parent, 0);
    }

    FakePlayerTaskConfigScreen(FakePlayerTask draft, Screen parent, int actionPage) {
        super(Component.literal("STAHelp 假人任务配置"));
        this.draft = draft;
        this.parent = parent;
        this.isNew = draft == null || FakePlayerTaskStore.find(draft.id) == null;
        this.actionPage = actionPage;
    }

    @Override
    protected void init() {
        if (draft == null) {
            if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen());
            }
            return;
        }
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        left = panelLeft + 14;
        right = panelLeft + panelWidth - 14;
        rowsTop = panelTop + 174;
        actionButtonsY = panelTop + panelHeight - 82;
        pageSize = Math.max(1, Math.min(PAGE_SIZE, (actionButtonsY - 8 - rowsTop) / ROW_HEIGHT));
        actionPage = Math.max(0, Math.min(actionPage, actionPageCount() - 1));

        nameBox = new EditBox(this.font, left + 74, panelTop + 39, 210, 18, Component.literal("任务名称"));
        nameBox.setMaxLength(32);
        nameBox.setValue(draft.name == null ? "" : draft.name);
        nameBox.setHint(Component.literal("任务名称"));
        addRenderableWidget(nameBox);

        if (draft.type == FakePlayerTask.Type.SINGLE) {
            botNameBox = new EditBox(this.font, left + 86, panelTop + 66, 180, 18, Component.literal("假人名称"));
            botNameBox.setMaxLength(16);
            botNameBox.setValue(draft.botName == null ? "" : draft.botName);
            botNameBox.setHint(Component.literal("从收藏选择，或手动输入"));
            addRenderableWidget(botNameBox);

            Button pickFavorite = Button.builder(Component.literal("从收藏选取"), b -> {
                        syncDraft();
                        this.minecraft.setScreenAndShow(new FakePlayerFavoriteScreen(this, name -> {
                            this.draft.botName = name;
                            this.minecraft.setScreenAndShow(
                                    new FakePlayerTaskConfigScreen(this.draft, this.parent, this.actionPage));
                        }));
                    })
                    .bounds(left + 276, panelTop + 66, 104, 22).build();
            addRenderableWidget(pickFavorite);
        } else {
            prefixBox = new EditBox(this.font, left + 86, panelTop + 66, 130, 18, Component.literal("系列前缀"));
            prefixBox.setMaxLength(16);
            prefixBox.setValue(draft.prefix == null ? "bot_" : draft.prefix);
            prefixBox.setHint(Component.literal("例如 bot_"));
            addRenderableWidget(prefixBox);

            countBox = new EditBox(this.font, left + 86 + 190, panelTop + 66, 48, 18, Component.literal("数量"));
            countBox.setMaxLength(3);
            countBox.setValue(String.valueOf(Math.max(1, draft.count)));
            countBox.setHint(Component.literal("数量"));
            addRenderableWidget(countBox);
        }

        repeatBox = new EditBox(this.font, left + 86, panelTop + 106, 56, 18, Component.literal("重复次数"));
        repeatBox.setMaxLength(3);
        repeatBox.setValue(String.valueOf(Math.max(0, draft.repeatCount)));
        repeatBox.setHint(Component.literal("0=无限"));
        addRenderableWidget(repeatBox);

        int modeY = panelTop + 128;
        int modeX = left + 300;
        if (draft.type == FakePlayerTask.Type.MULTI) {
            Button parallelButton = Button.builder(
                            Component.literal(draft.parallel ? "并行" : "有序"), b -> {
                                syncDraft();
                                draft.parallel = !draft.parallel;
                                refresh(actionPage);
                            })
                    .bounds(modeX, modeY, 62, 22).build();
            addRenderableWidget(parallelButton);
            modeX += 68;
        }

        Button delayMode = Button.builder(
                        Component.literal(draft.uniformDelay ? "延迟：统一" : "延迟：独立"), b -> {
                            syncDraft();
                            draft.uniformDelay = !draft.uniformDelay;
                            refresh(actionPage);
                        })
                .bounds(modeX, modeY, 78, 22).build();
        addRenderableWidget(delayMode);

        if (draft.uniformDelay) {
            uniformDelayBox = new EditBox(this.font, modeX + 84, modeY, 42, 18,
                    Component.literal("统一延迟"));
            uniformDelayBox.setMaxLength(5);
            uniformDelayBox.setValue(String.valueOf(Math.max(0, draft.uniformDelayTicks)));
            uniformDelayBox.setHint(Component.literal("tick"));
            addRenderableWidget(uniformDelayBox);
        }

        commandEditors.clear();
        delayEditors.clear();
        for (int i = 0; i < pageSize; i++) {
            int index = actionPage * pageSize + i;
            if (index >= draft.actions.size()) {
                break;
            }
            FakePlayerTask.TaskAction action = draft.actions.get(index);
            int rowY = rowsTop + i * ROW_HEIGHT;

            EditBox command = new EditBox(this.font, left + 2, rowY + 2, 270, 18,
                    Component.literal("指令内容"));
            command.setMaxLength(160);
            command.setValue(action.command == null ? "" : action.command);
            command.setHint(Component.literal("例如 use / attack / spawn"));
            addRenderableWidget(command);
            commandEditors.add(command);

            EditBox delay = new EditBox(this.font, left + 300, rowY + 2, 42, 18, Component.literal("延迟"));
            delay.setMaxLength(5);
            delay.setValue(String.valueOf(Math.max(0, action.delayTicks)));
            delay.setEditable(!draft.uniformDelay);
            addRenderableWidget(delay);
            delayEditors.add(delay);

            final int removeIndex = index;
            Button remove = Button.builder(Component.literal("x"), b -> {
                        syncDraft();
                        if (removeIndex >= 0 && removeIndex < draft.actions.size()) {
                            draft.actions.remove(removeIndex);
                            refresh(Math.min(actionPage, Math.max(0,
                                    (draft.actions.size() - 1) / pageSize)));
                        }
                    })
                    .bounds(right - 20, rowY, 18, 22).build();
            addRenderableWidget(remove);

            Button up = Button.builder(Component.literal("↑"), b -> moveAction(index, -1))
                    .bounds(right - 64, rowY, 18, 22).build();
            up.active = index > 0;
            addRenderableWidget(up);

            Button down = Button.builder(Component.literal("↓"), b -> moveAction(index, 1))
                    .bounds(right - 42, rowY, 18, 22).build();
            down.active = index < draft.actions.size() - 1;
            addRenderableWidget(down);
        }

        Button addAction = Button.builder(Component.literal("+ 添加动作"), b -> {
                    syncDraft();
                    this.minecraft.setScreenAndShow(new FakePlayerActionScreen(this, fragment -> {
                        draft.actions.add(new FakePlayerTask.TaskAction(fragment, 20));
                        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(
                                draft, parent, Math.max(0, (draft.actions.size() - 1) / pageSize)));
                    }));
                })
                .bounds(left, actionButtonsY, 88, 22).build();
        addRenderableWidget(addAction);

        Button prev = Button.builder(Component.literal("‹"), b -> {
                    syncDraft();
                    refresh(actionPage - 1);
                })
                .bounds(left + 94, actionButtonsY, 24, 22).build();
        prev.active = actionPage > 0;
        addRenderableWidget(prev);

        Button next = Button.builder(Component.literal("›"), b -> {
                    syncDraft();
                    refresh(actionPage + 1);
                })
                .bounds(left + 122, actionButtonsY, 24, 22).build();
        next.active = (actionPage + 1) * pageSize < draft.actions.size();
        addRenderableWidget(next);

        int footerY = panelTop + panelHeight - 26;
        Button save = Button.builder(Component.literal("保存"), b -> save())
                .bounds(left, footerY, 58, 22).build();
        addRenderableWidget(save);

        Button cancel = Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen()))
                .bounds(left + 64, footerY, 58, 22).build();
        addRenderableWidget(cancel);

        Button delete = Button.builder(Component.literal("删除"), b -> {
                    FakePlayerTaskStore.remove(draft.id);
                    this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen());
                })
                .bounds(left + 128, footerY, 52, 22).build();
        delete.active = !isNew;
        addRenderableWidget(delete);

        Button copy = Button.builder(Component.literal("复制"), b -> copyTask())
                .bounds(left + 186, footerY, 52, 22).build();
        addRenderableWidget(copy);

    }

    Screen listParent() {
        return parent;
    }

    private void syncDraft() {
        if (draft == null) {
            return;
        }
        if (nameBox != null) {
            draft.name = nameBox.getValue().trim();
        }
        if (draft.type == FakePlayerTask.Type.SINGLE) {
            if (botNameBox != null) {
                draft.botName = botNameBox.getValue().trim();
            }
        } else {
            if (prefixBox != null) {
                draft.prefix = prefixBox.getValue().trim();
            }
            if (countBox != null) {
                draft.count = parseInt(countBox.getValue(), Math.max(1, draft.count), 1, 64);
            }
        }
        if (repeatBox != null) {
            draft.repeatCount = parseInt(repeatBox.getValue(), Math.max(0, draft.repeatCount), 0, 999);
        }
        if (uniformDelayBox != null) {
            draft.uniformDelayTicks = parseInt(uniformDelayBox.getValue(),
                    Math.max(0, draft.uniformDelayTicks), 0, 72000);
        }
        for (int i = 0; i < delayEditors.size(); i++) {
            int index = actionPage * pageSize + i;
            if (index < draft.actions.size()) {
                FakePlayerTask.TaskAction action = draft.actions.get(index);
                if (i < commandEditors.size()) {
                    action.command = commandEditors.get(i).getValue().trim();
                }
                action.delayTicks = parseInt(delayEditors.get(i).getValue(), 20, 0, 72000);
            }
        }
    }

    private void save() {
        syncDraft();
        if (draft.type == FakePlayerTask.Type.SINGLE && (draft.botName == null || draft.botName.isBlank())) {
            if (this.minecraft.gui != null) {
                this.minecraft.gui.chatListener().handleSystemMessage(
                        Component.literal("请先从收藏选择假人，或手动填写假人名称。")
                                .withStyle(ChatFormatting.YELLOW), false);
            }
            return;
        }
        if (draft.type == FakePlayerTask.Type.MULTI) {
            if (draft.prefix == null || draft.prefix.isBlank()) {
                draft.prefix = "bot_";
            }
            draft.count = Math.max(1, draft.count);
        }
        if (draft.name == null || draft.name.isBlank()) {
            draft.name = FakePlayerTaskStore.nextTaskName();
        }
        FakePlayerTaskStore.replace(draft);
        this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen());
    }

    private void copyTask() {
        syncDraft();
        FakePlayerTask copy = draft.copy();
        copy.id = java.util.UUID.randomUUID().toString();
        copy.name = (draft.name == null || draft.name.isBlank() ? "任务" : draft.name) + " 副本";
        FakePlayerTaskStore.add(copy);
        this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(copy, parent));
    }

    private void moveAction(int index, int delta) {
        syncDraft();
        int target = index + delta;
        if (index < 0 || target < 0 || index >= draft.actions.size() || target >= draft.actions.size()) {
            return;
        }
        FakePlayerTask.TaskAction moved = draft.actions.remove(index);
        draft.actions.add(target, moved);
        refresh(actionPage);
    }

    private void refresh(int page) {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskConfigScreen(draft, parent, Math.max(0, page)));
        }
    }

    private static int parseInt(String value, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(value.trim())));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (countBox != null) {
            String digits = countBox.getValue().replaceAll("[^0-9]", "");
            if (!digits.equals(countBox.getValue())) {
                countBox.setValue(digits);
            }
        }
        if (repeatBox != null) {
            String digits = repeatBox.getValue().replaceAll("[^0-9]", "");
            if (!digits.equals(repeatBox.getValue())) {
                repeatBox.setValue(digits);
            }
        }
        if (uniformDelayBox != null) {
            String digits = uniformDelayBox.getValue().replaceAll("[^0-9]", "");
            if (!digits.equals(uniformDelayBox.getValue())) {
                uniformDelayBox.setValue(digits);
            }
        }
        for (EditBox editor : delayEditors) {
            String digits = editor.getValue().replaceAll("[^0-9]", "");
            if (!digits.equals(editor.getValue())) {
                editor.setValue(digits);
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        int bottom = panelTop + panelHeight;
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE, panelLeft, panelTop, panelWidth, panelHeight);
        for (int i = 0; i < pageSize; i++) {
            int index = actionPage * pageSize + i;
            if (index >= draft.actions.size()) {
                break;
            }
            int rowY = rowsTop + i * ROW_HEIGHT;
            extractor.fill(left, rowY, right, rowY + 22, i % 2 == 0 ? 0x30000000 : 0x40000000);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        extractor.text(this.font, Component.literal((isNew ? "新建假人任务" : "假人任务配置") + "：")
                .withStyle(ChatFormatting.WHITE), left, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal(draft.type == FakePlayerTask.Type.SINGLE ? "单假人" : "多假人")
                .withStyle(ChatFormatting.YELLOW), left + 150, panelTop + 12, 0xFFFFD24A);

        extractor.text(this.font, Component.literal("任务名称"), left, panelTop + 44, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("重复次数"), left, panelTop + 111, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("0 = 无限循环"), left + 148, panelTop + 111, 0xFF7E8C9C);

        if (draft.type == FakePlayerTask.Type.SINGLE) {
            extractor.text(this.font, Component.literal("假人名称"), left, panelTop + 71, 0xFFA0A0A0);
            extractor.text(this.font, Component.literal("从收藏选取，或手动输入"), left, panelTop + 94, 0xFF7E8C9C);
        } else {
            extractor.text(this.font, Component.literal("系列前缀"), left, panelTop + 71, 0xFFA0A0A0);
            extractor.text(this.font, Component.literal("数量"), left + 240, panelTop + 71, 0xFFA0A0A0);
        }

        String layout = draft.type == FakePlayerTask.Type.MULTI
                ? (draft.parallel ? "并行：按动作轮转所有假人" : "有序：每个假人跑完整套动作")
                : "单假人";
        extractor.text(this.font, Component.literal("动作列表（" + layout + "）"), left, rowsTop - 20, 0xFFA0A0A0);
        extractor.text(this.font, Component.literal("指令 / 动作片段"), left, rowsTop - 8, 0xFF7E8C9C);
        extractor.text(this.font, Component.literal(draft.uniformDelay ? "统一延迟 tick" : "延迟 tick"),
                left + 282, rowsTop - 8, 0xFF7E8C9C);

        int hintY = actionButtonsY - 20;
        if (hintY >= rowsTop + pageSize * ROW_HEIGHT + 4) {
            extractor.text(this.font, Component.literal("延迟是当前动作结束后、下一个动作开始前的等待时间。"),
                    left, hintY, 0xFF7E8C9C);
        }
        extractor.text(this.font, Component.literal((actionPage + 1) + " / " + actionPageCount()),
                right - 70, actionButtonsY + 4, 0xFF7E8C9C);
    }

    private int actionPageCount() {
        return Math.max(1, (draft.actions.size() + pageSize - 1) / pageSize);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent != null ? parent : new FakePlayerTaskListScreen());
        }
    }
}
