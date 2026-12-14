package com.theaquajason.gerlofmcs.autofisher.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.theaquajason.gerlofmcs.autofisher.AutoFishMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Persistent JSON configuration for GerlofMC's AutoFisher.
 */
public class AutoFishConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("gerlofmcs-autofisher.json");

	public enum MinigameTargetPosition {
		RIGHT("Rechterkant (index 10)"),
		CENTER("Midden (index 9)"),
		LEFT("Linkerkant (index 8)");

		private final String label;

		MinigameTargetPosition(String label) {
			this.label = label;
		}

		public Component getDisplayName() {
			return Component.literal(label);
		}
	}

	// Algemeen (General)
	public boolean enabled = false;
	public boolean showHudStatus = true;
	public boolean debugLogging = false;

	// Hengel & Bescherming (Rod Management)
	public boolean multiRod = true;
	public boolean breakProtection = true;
	public int minDurability = 5;

	// Timing & Vertraging (Delays & Anti-Detect)
	public int baseRecastDelayTicks = 20;
	public int randomExtraDelayTicks = 15;
	public MinigameTargetPosition minigameTargetPosition = MinigameTargetPosition.RIGHT;

	// Open Water Detection
	public boolean enableOpenWaterCheck = true;
	public boolean warnOpenWater = true;
	public boolean pauseOutsideOpenWater = false;

	public void clamp() {
		if (minDurability < 1) {
			minDurability = 1;
		} else if (minDurability > 60) {
			minDurability = 60;
		}

		if (baseRecastDelayTicks < 5) {
			baseRecastDelayTicks = 5;
		} else if (baseRecastDelayTicks > 100) {
			baseRecastDelayTicks = 100;
		}

		if (randomExtraDelayTicks < 0) {
			randomExtraDelayTicks = 0;
		} else if (randomExtraDelayTicks > 60) {
			randomExtraDelayTicks = 60;
		}

		if (minigameTargetPosition == null) {
			minigameTargetPosition = MinigameTargetPosition.RIGHT;
		}
	}

	public static AutoFishConfig load() {
		if (Files.exists(CONFIG_PATH)) {
			try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
				AutoFishConfig loaded = GSON.fromJson(reader, AutoFishConfig.class);
				if (loaded != null) {
					loaded.clamp();
					return loaded;
				}
			} catch (Exception e) {
				AutoFishMod.LOGGER.warn("Kon config niet lezen ({}), standaardwaarden worden gebruikt.", CONFIG_PATH, e);
			}
		}

		AutoFishConfig defaults = new AutoFishConfig();
		defaults.save();
		return defaults;
	}

	public void save() {
		clamp();
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			AutoFishMod.LOGGER.error("Kon config niet opslaan naar {}", CONFIG_PATH, e);
		}
	}

	public void resetDefaults() {
		this.enabled = false;
		this.showHudStatus = true;
		this.debugLogging = false;
		this.multiRod = true;
		this.breakProtection = true;
		this.minDurability = 5;
		this.baseRecastDelayTicks = 20;
		this.randomExtraDelayTicks = 15;
		this.minigameTargetPosition = MinigameTargetPosition.RIGHT;
		this.enableOpenWaterCheck = true;
		this.warnOpenWater = true;
		this.pauseOutsideOpenWater = false;
		save();
	}
}
