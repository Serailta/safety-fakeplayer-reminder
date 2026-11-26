package com.wong.safety.mixin;

import com.wong.safety.TpsMonitor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Carpet 的 /log tps 把性能数据放在 tab 列表页脚。
 * 这里只读取页脚文本，不改变任何渲染结果。
 */
@Mixin(PlayerTabOverlay.class)
public final class PlayerTabOverlayMixin {
    @Inject(method = "setFooter", at = @At("HEAD"))
    private void safetyFakeplayer$captureTpsFooter(Component footer, CallbackInfo ci) {
        TpsMonitor.acceptFooter(footer);
    }
}
