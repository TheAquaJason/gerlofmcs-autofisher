package com.theaquajason.gerlofmcs.autofisher;

import com.theaquajason.gerlofmcs.autofisher.config.AutoFishConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders a subtle status HUD overlay when AutoFisher is enabled.
 */
public final class AutoFishHud {
	private AutoFishHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		AutoFishConfig config = AutoFishMod.CONFIG;
		if (config == null || !config.showHudStatus || !config.enabled) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}

		List<Component> lines = new ArrayList<>(3);
		FishStateMachine sm = AutoFishMod.STATE_MACHINE;
		String stateText = switch (sm.getState()) {
			case IDLE -> "Gereed";
			case CASTING -> "Uitwerpen...";
			case WAITING_FOR_BITE -> "Wachten op beet";
			case IN_MINIGAME -> "Minigame!";
			case COOLDOWN -> "Cooldown (" + sm.getStateTicks() + "/" + sm.getCurrentCooldownTargetTicks() + ")";
		};

		lines.add(Component.literal("[AutoFisher] ")
				.withStyle(ChatFormatting.GOLD)
				.append(Component.literal(stateText).withStyle(ChatFormatting.GREEN)));

		ItemStack rod = client.player.getMainHandItem().is(Items.FISHING_ROD)
				? client.player.getMainHandItem()
				: client.player.getOffhandItem();

		if (rod.is(Items.FISHING_ROD) && rod.isDamageableItem()) {
			int remaining = rod.getMaxDamage() - rod.getDamageValue();
			int max = rod.getMaxDamage();
			ChatFormatting durColor = remaining <= config.minDurability
					? ChatFormatting.RED
					: (remaining <= config.minDurability + 10 ? ChatFormatting.YELLOW : ChatFormatting.AQUA);
			lines.add(Component.literal("Hengel: ")
					.withStyle(ChatFormatting.GRAY)
					.append(Component.literal(remaining + "/" + max).withStyle(durColor)));
		}

		if (config.enableOpenWaterCheck) {
			Boolean open = sm.getLastOpenWaterStatus();
			Component openComp;
			if (open == null) {
				openComp = Component.literal("Wachten...").withStyle(ChatFormatting.GRAY);
			} else if (open) {
				openComp = Component.literal("JA").withStyle(ChatFormatting.GREEN);
			} else {
				openComp = Component.literal("NEE").withStyle(ChatFormatting.RED);
			}
			lines.add(Component.literal("Open Water: ")
					.withStyle(ChatFormatting.GRAY)
					.append(openComp));
		}

		int x = 8;
		int y = 8;
		int lineHeight = client.font.lineHeight + 2;
		int maxWidth = 0;
		for (Component line : lines) {
			maxWidth = Math.max(maxWidth, client.font.width(line));
		}
		int totalHeight = lines.size() * lineHeight - 2;

		graphics.fill(x - 4, y - 3, x + maxWidth + 4, y + totalHeight + 3, 0x99000000);
		for (int i = 0; i < lines.size(); i++) {
			graphics.text(client.font, lines.get(i), x, y + i * lineHeight, 0xFFFFFFFF);
		}
	}
}
