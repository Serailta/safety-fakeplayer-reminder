package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** 接收任务与本地任务同名时的对比与选择。 */
final class TaskImportConflictScreen extends Screen {
    private static final int PANEL_WIDTH = 640;
    private static final int PANEL_HEIGHT = 420;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");

    private final FakePlayerTask local;
    private final FakePlayerTask incoming;
    private final String shareId;
    private final boolean localRunning;
    private final java.util.function.Consumer<String> onFinished;
    private final String targetGroupId;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    TaskImportConflictScreen(FakePlayerTask local, FakePlayerTask incoming, String shareId) {
        this(local, incoming, shareId, null, null);
    }

    TaskImportConflictScreen(FakePlayerTask local, FakePlayerTask incoming, String shareId,
                             java.util.function.Consumer<String> onFinished, String targetGroupId) {
        super(Component.literal("STAHelp 任务同名"));
        this.local = local;
        this.incoming = incoming;
        this.shareId = shareId;
        this.onFinished = onFinished;
        this.targetGroupId = targetGroupId;
        this.localRunning = local != null && FakePlayerTaskManager.isRunning(local.id);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;
        int y = panelTop + panelHeight - 40;

        addRenderableWidget(Button.builder(Component.literal("保留本地"), b -> {
            finish("已保留本地任务：" + safe(local.name), local == null ? incoming.id : local.id);
        }).bounds(panelLeft + 20, y, 104, 22).build());

        Button keepIncoming = Button.builder(Component.literal("保留接收"), b -> {
            if (targetGroupId != null) incoming.groupId = targetGroupId;
            incoming.id = java.util.UUID.randomUUID().toString();
            FakePlayerTaskStore.remove(local.id);
            FakePlayerTaskStore.add(incoming);
            FakePlayerTaskStore.save();
            finish("已用接收任务替换本地任务：" + safe(incoming.name), incoming.id);
        }).bounds(panelLeft + 132, y, 104, 22).build();
        keepIncoming.active = !localRunning;
        addRenderableWidget(keepIncoming);

        addRenderableWidget(Button.builder(Component.literal("同时保留"), b -> {
            if (targetGroupId != null) incoming.groupId = targetGroupId;
            incoming.id = java.util.UUID.randomUUID().toString();
            incoming.name = FakePlayerTaskStore.uniqueCopyName(incoming.name);
            FakePlayerTaskStore.add(incoming);
            FakePlayerTaskStore.save();
            finish("已保留两份任务，接收任务命名为：" + safe(incoming.name), incoming.id);
        }).bounds(panelLeft + 244, y, 116, 22).build());

        addRenderableWidget(Button.builder(Component.literal("取消接收"), b -> {
            if (onFinished != null) {
                onFinished.accept(local == null ? incoming.id : local.id);
            } else if (this.minecraft != null) {
                this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen());
            }
        }).bounds(panelLeft + panelWidth - 84, y, 64, 22).build());
    }

    private void finish(String message, String resultId) {
        if (onFinished != null) {
            onFinished.accept(resultId);
            return;
        }
        TaskShareHandler.discard(shareId);
        if (this.minecraft != null) {
            SafetyFakeplayerReminder.sendChat(this.minecraft, Component.literal(message)
                    .withStyle(ChatFormatting.GREEN));
            this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        this.extractTransparentBackground(extractor);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                panelLeft, panelTop, panelWidth, panelHeight);

        extractor.text(this.font, Component.literal("已存在同名任务").withStyle(ChatFormatting.WHITE),
                panelLeft + 16, panelTop + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("对比本地与接收任务，选择要保留的版本。")
                        .withStyle(ChatFormatting.GRAY),
                panelLeft + 16, panelTop + 28, 0xFF9AA7B4);

        int left = panelLeft + 18;
        int right = panelLeft + panelWidth / 2 + 8;
        drawTask(extractor, local, left, panelTop + 50, "本地任务");
        drawTask(extractor, incoming, right, panelTop + 50, "接收任务");

        if (localRunning) {
            extractor.text(this.font, Component.literal("本地任务正在运行，不能直接替换；可保留本地或同时保留。")
                            .withStyle(ChatFormatting.GOLD),
                    panelLeft + 18, panelTop + panelHeight - 54, 0xFFFFC65A);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private void drawTask(GuiGraphicsExtractor extractor, FakePlayerTask task,
                          int x, int y, String heading) {
        if (task == null) {
            return;
        }
        int width = panelWidth / 2 - 42;
        extractor.text(this.font, Component.literal(heading).withStyle(ChatFormatting.GOLD),
                x, y, 0xFFFFD27A);
        int line = y + 18;
        String type = task.type == FakePlayerTask.Type.MULTI ? "多假人" : "单假人";
        drawFit(extractor, "名称：" + safe(task.name), x, line, 0xFFD8E0E8, width);
        line += 12;
        drawFit(extractor, "类型：" + type, x, line, 0xFFAEB8C4, width);
        line += 12;
        drawFit(extractor, "目标：" + safe(FakePlayerTaskStore.targetLabel(task)),
                x, line, 0xFFAEB8C4, width);
        line += 12;
        int actions = task.actions == null ? 0 : task.actions.size();
        drawFit(extractor, "循环：" + task.repeatCount + "    动作：" + actions + " 条",
                x, line, 0xFFAEB8C4, width);
        line += 12;
        drawFit(extractor, "模式：" + (task.parallel ? "并行" : "有序")
                        + "    延迟：" + (task.uniformDelay ? "统一 " + task.uniformDelayTicks + "t" : "独立"),
                x, line, 0xFFAEB8C4, width);
        line += 18;

        extractor.text(this.font, Component.literal("动作：").withStyle(ChatFormatting.GRAY),
                x, line, 0xFF8E9AA6);
        line += 12;
        if (actions == 0) {
            extractor.text(this.font, Component.literal("（无）"), x + 8, line, 0xFF7E8A96);
            return;
        }
        for (int i = 0; i < actions && i < 16; i++) {
            FakePlayerTask.TaskAction action = task.actions.get(i);
            String command = action == null ? "" : safe(action.command);
            String text = (i + 1) + ". " + command + "  (" + (action == null ? 20 : action.delayTicks) + "t)";
            drawFit(extractor, text, x + 8, line, 0xFFD6DEE8, width - 8);
            line += 11;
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
        if (onFinished != null) {
            onFinished.accept(local == null ? incoming.id : local.id);
            return;
        }
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(new FakePlayerTaskListScreen());
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
