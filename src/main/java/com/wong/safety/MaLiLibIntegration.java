package com.wong.safety;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 可选的 MaLiLib 配置页注册。
 *
 * <p>MaLiLib 自带“配置界面切换器”，Masa 系模组（MiniHUD、Tweakeroo、Litematica）
 * 都通过它的 {@code ConfigScreenRegistry} 把自己的配置页挂进去。本类只在检测到
 * MaLiLib 时加载，并把 STAHelp 的 MaLiLib 配置页注册进同一个列表，因此可以
 * 从 MaLiLib 的配置界面直接切换到 STAHelp。</p>
 *
 * <p>MaLiLib 是编译期可选依赖；真正的注册代码放在内部类里，未安装 MaLiLib
 * 时不会触发 MaLiLib 类的解析。</p>
 */
final class MaLiLibIntegration {
    private static boolean registered;

    private MaLiLibIntegration() {
    }

    static void init() {
        if (registered || !FabricLoader.getInstance().isModLoaded("malilib")) {
            return;
        }

        try {
            MaLiLibRegistrar.register();
            registered = true;
            SafetyFakeplayerReminder.LOGGER.info("STAHelp: registered MaLiLib config screen");
        } catch (Throwable t) {
            // 不同 MaLiLib 小版本的注册类可能有差异；失败时保留 Cloth/内置配置页。
            SafetyFakeplayerReminder.LOGGER.warn("STAHelp: MaLiLib config screen registration failed", t);
        }
    }

    /** 只有确认 MaLiLib 已加载后才解析这个类。 */
    private static final class MaLiLibRegistrar {
        private MaLiLibRegistrar() {
        }

        static void register() {
            fi.dy.masa.malilib.registry.Registry.CONFIG_SCREEN.registerConfigScreenFactory(
                    new fi.dy.masa.malilib.util.data.ModInfo(SafetyFakeplayerReminder.MOD_ID,
                            "STAHelp", MaLiLibConfigScreen::new));
            // 组合键依赖 MaLiLib 的 KeybindMulti；必须在 MaLiLib 已加载时注册。
            MaLiLibHotkeys.init();
        }

        static void reloadHotkeys() {
            MaLiLibHotkeys.applyFromConfig();
        }
    }

    /** 配置重载后同步 MaLiLib 组合键；未安装 MaLiLib 时安全跳过。 */
    static void reloadHotkeys() {
        if (!FabricLoader.getInstance().isModLoaded("malilib")) {
            return;
        }
        try {
            MaLiLibRegistrar.reloadHotkeys();
        } catch (Throwable t) {
            SafetyFakeplayerReminder.LOGGER.warn("STAHelp: MaLiLib combo hotkey reload failed", t);
        }
    }
}
