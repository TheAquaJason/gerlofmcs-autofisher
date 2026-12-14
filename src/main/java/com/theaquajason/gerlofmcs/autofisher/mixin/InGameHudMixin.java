package com.theaquajason.gerlofmcs.autofisher.mixin;

import com.theaquajason.gerlofmcs.autofisher.AutoFishMod;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts Action Bar (overlay) messages on {@link Hud#setOverlayMessage(Component, boolean)}.
 */
@Mixin(Hud.class)
public class InGameHudMixin {
	@Inject(method = "setOverlayMessage", at = @At("HEAD"))
	private void autofisher$onSetOverlayMessage(Component message, boolean animateColor, CallbackInfo ci) {
		AutoFishMod.STATE_MACHINE.onActionBarMessage(message);
	}
}
