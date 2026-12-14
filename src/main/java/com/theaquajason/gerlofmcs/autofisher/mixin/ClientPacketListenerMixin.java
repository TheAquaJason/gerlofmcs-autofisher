package com.theaquajason.gerlofmcs.autofisher.mixin;

import com.theaquajason.gerlofmcs.autofisher.AutoFishMod;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts incoming sound packets to detect fishing bobber splash events.
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleSoundEvent", at = @At("TAIL"))
	private void autofisher$onHandleSoundEvent(ClientboundSoundPacket packet, CallbackInfo ci) {
		AutoFishMod.STATE_MACHINE.onSoundEvent(packet);
	}
}
