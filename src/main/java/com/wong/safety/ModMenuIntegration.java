package com.wong.safety;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 让 Mod Menu 的设置按钮直接打开本模组的配置界面。
 *
 * <p>Mod Menu 是可选依赖；没有安装时这个入口不会被使用。</p>
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        // 安装了 Cloth Config 时使用统一风格的配置页；否则保留自带的轻量页面。
        if (FabricLoader.getInstance().isModLoaded("cloth-config")) {
            return ClothConfigScreen::create;
        }
        return SafetyConfigScreen::new;
    }
}
