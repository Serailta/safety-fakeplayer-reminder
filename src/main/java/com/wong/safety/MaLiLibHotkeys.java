package com.wong.safety;

import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.event.InputEventHandler;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * MaLiLib 组合快捷键。
 *
 * <p>原版 {@code KeyMapping} 只能记录一个键，无法表达 Ctrl+Shift+K 这类组合。
 * MaLiLib 的 {@code ConfigHotkey}/{@code KeybindMulti} 原生支持多键组合，因此
 * 组合键只在 MaLiLib 存在时启用；单键快捷键仍然使用原版 KeyMapping，两者互不冲突。</p>
 *
 * <p>这个类只在确认 MaLiLib 已加载后由 {@link MaLiLibIntegration} 解析。</p>
 */
final class MaLiLibHotkeys {
    private static ConfigHotkey configHotkey;
    private static ConfigHotkey menuHotkey;
    private static boolean initialized;

    /**
     * MaLiLib 的 hotkeyMap 不会自动从 KeybindCategory 构建，必须作为
     * IKeybindProvider 注册；否则按键回调永远不会被分发。
     */
    private static final IKeybindProvider PROVIDER = new IKeybindProvider() {
        @Override
        public void addKeysToMap(fi.dy.masa.malilib.hotkeys.IKeybindManager manager) {
            if (configHotkey != null) {
                manager.addKeybindToMap(configHotkey.getKeybind());
            }
            if (menuHotkey != null) {
                manager.addKeybindToMap(menuHotkey.getKeybind());
            }
        }

        @Override
        public void addHotkeys(fi.dy.masa.malilib.hotkeys.IKeybindManager manager) {
            // KeybindCategory 已通过 addHotkeysForCategory 注册，这里只需要映射按键。
        }
    };

    private MaLiLibHotkeys() {
    }

    static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        configHotkey = new ConfigHotkey("stahelp_open_config_combo", "",
                KeybindSettings.PRESS_ALLOWEXTRA,
                "组合键：打开 STAHelp 设置（支持 Ctrl/Shift/Alt 组合）");
        configHotkey.setPrettyName("组合键：打开设置");
        configHotkey.getKeybind().setCallback((action, keybind) -> {
            if (action != KeyAction.PRESS) {
                return false;
            }
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> SafetyFakeplayerReminder.openConfig(client));
            return true;
        });

        menuHotkey = new ConfigHotkey("stahelp_open_menu_combo", "X,Z",
                KeybindSettings.PRESS_ALLOWEXTRA,
                "组合键：打开假人管理（默认 X+Z）");
        menuHotkey.setPrettyName("组合键：打开假人管理");
        menuHotkey.getKeybind().setCallback((action, keybind) -> {
            if (action != KeyAction.PRESS) {
                return false;
            }
            Minecraft client = Minecraft.getInstance();
            if (client.player != null && client.getConnection() != null) {
                client.execute(() -> FakePlayerMenu.showMenu(client));
            }
            return true;
        });

        InputEventHandler.getKeybindManager().registerKeybindProvider(PROVIDER);
        InputEventHandler.getKeybindManager().addHotkeysForCategory(
                "STAHelp", "STAHelp 组合快捷键", List.of(configHotkey, menuHotkey));

        applyFromConfig();
        refreshBindings();
    }

    static ConfigHotkey configHotkey() {
        return configHotkey;
    }

    static ConfigHotkey menuHotkey() {
        return menuHotkey;
    }

    /** 把配置里的组合键字符串恢复到 MaLiLib hotkey。 */
    static void applyFromConfig() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }
        if (configHotkey != null) {
            configHotkey.setHotkeyStringValue(config.comboConfigShortcut == null
                    ? "" : config.comboConfigShortcut);
        }
        if (menuHotkey != null) {
            menuHotkey.setHotkeyStringValue(config.comboMenuShortcut == null
                    || config.comboMenuShortcut.isBlank() ? "X,Z" : config.comboMenuShortcut);
        }
        refreshBindings();
    }

    /** 重建 MaLiLib 的 hotkeyMap，使新绑定的组合键立即生效。 */
    static void refreshBindings() {
        InputEventHandler.getKeybindManager().updateUsedKeys();
    }

    /** MaLiLib 配置页保存时，把编辑后的组合键写回 SafetyConfig。 */
    static void saveToConfig() {
        SafetyConfig config = SafetyFakeplayerReminder.CONFIG;
        if (config == null) {
            return;
        }
        if (configHotkey != null) {
            config.comboConfigShortcut = configHotkey.getHotkeyStringValue();
        }
        if (menuHotkey != null) {
            config.comboMenuShortcut = menuHotkey.getHotkeyStringValue();
        }
        refreshBindings();
    }
}
