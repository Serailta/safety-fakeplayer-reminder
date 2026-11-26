package com.wong.safety;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/** 从 Minecraft 本地皮肤缓存读取玩家头像，避免把 UUID 发给第三方头像站。 */
final class PlayerAvatarLoader {
    private static BufferedImage cachedAvatar;
    private static String cachedKey = "";

    private PlayerAvatarLoader() {
    }

    static BufferedImage load(Minecraft client) {
        try {
            if (client == null || client.gameDirectory == null) {
                return null;
            }
            String hash = PerformanceSnapshot.skinHash(client);
            String key = (client.player == null ? "-" : client.player.getUUID()) + ":" + hash;
            if (hash.length() >= 3 && key.equals(cachedKey) && cachedAvatar != null) {
                return cachedAvatar;
            }
            Path file = fromSkinTexture(client, key);
            if (cachedAvatar != null && file != null) {
                return cachedAvatar;
            }
            String player = client.player == null ? "" : client.player.getGameProfile().name();
            if (file == null) {
                file = findSkinFile(client.gameDirectory.toPath(), hash, player);
            }
            if (file == null) {
                return cachedAvatar;
            }
            BufferedImage skin = ImageIO.read(file.toFile());
            if (skin == null) {
                return cachedAvatar;
            }
            cachedAvatar = cropHead(skin);
            cachedKey = key;
            return cachedAvatar;
        } catch (Throwable ignored) {
            return null;
        }
    }


    /** Prefer the skin texture already registered by Minecraft; this works with CustomSkinLoader too. */
    private static Path fromSkinTexture(Minecraft client, String key) {
        try {
            if (client.player == null || client.getConnection() == null) {
                return null;
            }
            PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
            if (info == null) {
                return null;
            }
            AbstractTexture texture = client.getTextureManager().getTexture(info.getSkin().body().texturePath());
            if (!(texture instanceof DynamicTexture dynamic)) {
                return null;
            }
            NativeImage pixels = dynamic.getPixels();
            if (pixels == null || pixels.getWidth() < 16 || pixels.getHeight() < 16) {
                return null;
            }
            int w = pixels.getWidth();
            int h = pixels.getHeight();
            BufferedImage skin = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int[] abgr = pixels.getPixelsABGR();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int v = abgr[y * w + x];
                    int argb = (v & 0xFF00FF00) | ((v & 0xFF) << 16) | ((v >> 16) & 0xFF);
                    skin.setRGB(x, y, argb);
                }
            }
            cachedAvatar = cropHead(skin);
            cachedKey = key;
            return client.gameDirectory.toPath(); // non-null marker; avatar is already cached
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Path findSkinFile(Path gameDir, String hash, String player) {
        String sub = hash.length() >= 2 ? hash.substring(0, 2) : "";
        Path cursor = gameDir;
        for (int i = 0; i < 5 && cursor != null; i++) {
            if (!sub.isEmpty()) {
                Path file = cursor.resolve("assets").resolve("skins").resolve(sub).resolve(hash);
                if (Files.isRegularFile(file)) {
                    return file;
                }
            }
            if (player != null && !player.isBlank()) {
                Path local = cursor.resolve("CustomSkinLoader").resolve("LocalSkin")
                        .resolve("skins").resolve(player + ".png");
                if (Files.isRegularFile(local)) {
                    return local;
                }
            }
            cursor = cursor.getParent();
        }
        return null;
    }

    private static BufferedImage cropHead(BufferedImage skin) {
        int size = 64;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(skin, 4, 4, 56, 56, 8, 8, 16, 16, null);
        // 帽子层，透明像素不影响底图。
        g.drawImage(skin, 4, 4, 56, 56, 40, 8, 48, 16, null);
        g.dispose();
        return out;
    }
}
