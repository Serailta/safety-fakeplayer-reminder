package com.wong.safety;

import net.minecraft.client.Minecraft;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 本地玩家只发一个/多个问号时，自动在聊天里接一句话。
 *
 * <p>只监听本地发出的聊天，不监听其他玩家，避免在公共服务器上
 * 替陌生人自动回复造成刷屏。自动回复不会再触发自身。</p>
 */
final class QuestionResponder {
    private static final String[] REPLIES = {
            "、、？？？",
            "、、qycwyq",
            "、、发生什么事了？"
    };

    private static long lastReplyAt;
    private static boolean sendingReply;

    private QuestionResponder() {
    }

    static void reset() {
        lastReplyAt = 0L;
        sendingReply = false;
    }

    static void onLocalChat(String message) {
        if (message == null || sendingReply) {
            return;
        }
        String trimmed = message.trim();
        if (!trimmed.matches("[?？]+")) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.connection == null) {
            return;
        }

        // worldtest 与自动回复相互独立：即使关闭了问号回复，也仍然查询服务器状况。
        ServuxWorldtest.request(client);
        TpsMonitor.requestRefresh(client);

        if (SafetyFakeplayerReminder.CONFIG == null
                || !SafetyFakeplayerReminder.CONFIG.questionReply) {
            return;
        }

        long now = System.currentTimeMillis();
        long cooldown = SafetyFakeplayerReminder.CONFIG.questionReplyCooldownSeconds * 1000L;
        if (now < lastReplyAt || now - lastReplyAt < cooldown) {
            return;
        }
        lastReplyAt = now;
        String reply = REPLIES[ThreadLocalRandom.current().nextInt(REPLIES.length)];
        sendingReply = true;
        client.execute(() -> {
            try {
                if (client.player != null && client.player.connection != null) {
                    client.player.connection.sendChat(reply);
                }
            } finally {
                sendingReply = false;
            }
        });
    }
}
