package com.theaquajason.gerlofmcs.autofisher;

import com.mojang.blaze3d.platform.InputConstants;
import com.theaquajason.gerlofmcs.autofisher.config.AutoFishConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint for GerlofMC's AutoFisher mod.
 */
public class AutoFishMod implements ClientModInitializer {
	public static final String MOD_ID = "gerlofmcs-autofisher";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static AutoFishConfig CONFIG;
	public static final FishStateMachine STATE_MACHINE = new FishStateMachine();

	public static KeyMapping TOGGLE_KEY;
	public static KeyMapping DEBUG_KEY;
	public static KeyMapping CONFIG_KEY;

	@Override
	public void onInitializeClient() {
		CONFIG = AutoFishConfig.load();

		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(MOD_ID, "autofisher")
		);

		TOGGLE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key." + MOD_ID + ".toggle",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_K,
				category
		));

		DEBUG_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key." + MOD_ID + ".debug",
				InputConstants.Type.KEYSYM,
				InputConstants.UNKNOWN.getValue(),
				category
		));

		CONFIG_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key." + MOD_ID + ".config",
				InputConstants.Type.KEYSYM,
				InputConstants.UNKNOWN.getValue(),
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(STATE_MACHINE::onClientTick);
		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(MOD_ID, "status_hud"),
				AutoFishHud::render
		);

		LOGGER.info("GerlofMC's AutoFisher client initialized (press K to toggle).");
	}
}
