package com.theaquajason.gerlofmcs.autofisher;

import com.theaquajason.gerlofmcs.autofisher.config.AutoFishConfig;
import com.theaquajason.gerlofmcs.autofisher.config.AutoFishConfigScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Random;

/**
 * Client-side state machine that automates casting, bite detection,
 * Action Bar minigame timing, MultiRod, Break Protection, and Open Water checks.
 */
public class FishStateMachine {
	public enum State {
		IDLE,
		CASTING,
		WAITING_FOR_BITE,
		IN_MINIGAME,
		COOLDOWN
	}

	private static final int CAST_DELAY_TICKS = 5;
	private static final int BITE_VELOCITY_GRACE_TICKS = 20;
	private static final double BITE_VELOCITY_THRESHOLD = -0.05;
	private static final double BITE_SOUND_MAX_DIST_SQ = 9.0;
	private static final int OPEN_WATER_CHECK_TICKS = 10;
	private static final int WAITING_FAILSAFE_TICKS = 600; // 30 seconds
	private static final int MINIGAME_START_DEBOUNCE_TICKS = 6; // 300 ms lock after starting minigame
	private static final int MINIGAME_FAILSAFE_TICKS = 200; // 10 seconds

	private State state = State.IDLE;
	private int stateTicks = 0;
	private int currentCooldownTargetTicks = 20;
	private volatile boolean biteSoundDetected = false;
	private Boolean lastOpenWaterStatus = null;
	private boolean openWaterCheckedThisCast = false;

	private final ActionBarParser actionBarParser = new ActionBarParser();
	private final Random random = new Random();

	public State getState() {
		return state;
	}

	public Boolean getLastOpenWaterStatus() {
		return lastOpenWaterStatus;
	}

	public int getCurrentCooldownTargetTicks() {
		return currentCooldownTargetTicks;
	}

	public int getStateTicks() {
		return stateTicks;
	}

	public void toggleEnabled(Minecraft client) {
		AutoFishConfig config = AutoFishMod.CONFIG;
		config.enabled = !config.enabled;
		config.save();
		resetToIdle();

		if (client.player != null) {
			Component status = Component.literal("[AutoFisher] ")
					.withStyle(ChatFormatting.GOLD)
					.append(Component.literal(config.enabled ? "AAN" : "UIT")
							.withStyle(config.enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
			client.player.sendSystemMessage(status);
		}
		AutoFishMod.LOGGER.info("AutoFisher toggled {}", config.enabled ? "ON" : "OFF");
	}

	public void toggleDebug(Minecraft client) {
		AutoFishConfig config = AutoFishMod.CONFIG;
		config.debugLogging = !config.debugLogging;
		config.save();
		if (client.player != null) {
			Component status = Component.literal("[AutoFisher] Debug logging: ")
					.withStyle(ChatFormatting.GOLD)
					.append(Component.literal(config.debugLogging ? "AAN" : "UIT")
							.withStyle(config.debugLogging ? ChatFormatting.GREEN : ChatFormatting.RED));
			client.player.sendSystemMessage(status);
		}
		AutoFishMod.LOGGER.info("AutoFisher debug mode toggled {}", config.debugLogging ? "ON" : "OFF");
	}

	public void onClientTick(Minecraft client) {
		while (AutoFishMod.TOGGLE_KEY != null && AutoFishMod.TOGGLE_KEY.consumeClick()) {
			toggleEnabled(client);
		}
		while (AutoFishMod.DEBUG_KEY != null && AutoFishMod.DEBUG_KEY.consumeClick()) {
			toggleDebug(client);
		}
		while (AutoFishMod.CONFIG_KEY != null && AutoFishMod.CONFIG_KEY.consumeClick()) {
			if (client.gui.screen() == null) {
				client.gui.setScreen(new AutoFishConfigScreen(null));
			}
		}

		AutoFishConfig config = AutoFishMod.CONFIG;
		if (!config.enabled || client.player == null || client.level == null || client.gameMode == null) {
			if (state != State.IDLE) {
				resetToIdle();
			}
			return;
		}

		switch (state) {
			case IDLE -> {
				InteractionHand rodHand = ensureUsableRod(client.player);
				if (rodHand == null) {
					return;
				}
				if (client.player.fishing != null) {
					transitionTo(State.WAITING_FOR_BITE);
				} else {
					transitionTo(State.CASTING);
				}
			}
			case CASTING -> {
				stateTicks++;
				if (stateTicks >= CAST_DELAY_TICKS) {
					InteractionHand rodHand = ensureUsableRod(client.player);
					if (rodHand == null) {
						return;
					}
					if (client.player.fishing == null) {
						useFishingRod(client, rodHand, -1);
					}
					actionBarParser.reset();
					lastOpenWaterStatus = null;
					openWaterCheckedThisCast = false;
					transitionTo(State.WAITING_FOR_BITE);
				}
			}
			case WAITING_FOR_BITE -> {
				stateTicks++;
				if (stateTicks >= WAITING_FAILSAFE_TICKS) {
					AutoFishMod.LOGGER.warn("WAITING_FOR_BITE failsafe triggered after {} ticks; resetting.", stateTicks);
					InteractionHand rodHand = findAnyRodHand(client.player);
					if (client.player.fishing != null && rodHand != null) {
						useFishingRod(client, rodHand, -1);
						enterCooldown();
					} else {
						transitionTo(State.CASTING);
					}
					return;
				}

				FishingHook bobber = client.player.fishing;
				if (bobber == null) {
					if (stateTicks > 25) {
						transitionTo(State.CASTING);
					}
					return;
				}

				if (bobber.isInWater() && stateTicks >= OPEN_WATER_CHECK_TICKS && !openWaterCheckedThisCast) {
					openWaterCheckedThisCast = true;
					if (config.enableOpenWaterCheck) {
						boolean open = OpenWaterDetector.isOpenWater(client.level, bobber.blockPosition());
						lastOpenWaterStatus = open;
						if (!open) {
							if (config.warnOpenWater) {
								client.player.sendSystemMessage(
										Component.literal("[AutoFisher] Waarschuwing: dobber ligt NIET in open water (geen treasure loot)!")
												.withStyle(ChatFormatting.YELLOW)
								);
							}
							if (config.pauseOutsideOpenWater) {
								config.enabled = false;
								config.save();
								resetToIdle();
								client.player.sendSystemMessage(
										Component.literal("[AutoFisher] Gepauzeerd: dobber ligt buiten open water.")
												.withStyle(ChatFormatting.RED)
								);
								return;
							}
						}
					}
				}

				boolean velocityBite = stateTicks >= BITE_VELOCITY_GRACE_TICKS
						&& bobber.isInWater()
						&& bobber.getDeltaMovement().y < BITE_VELOCITY_THRESHOLD;

				if (biteSoundDetected || velocityBite) {
					InteractionHand rodHand = findAnyRodHand(client.player);
					if (rodHand == null) {
						resetToIdle();
						return;
					}
					if (config.debugLogging) {
						AutoFishMod.LOGGER.info(
								"[AutoFisher Debug] Bite detected (sound={}, velocity={}, vy={})",
								biteSoundDetected,
								velocityBite,
								String.format("%.4f", bobber.getDeltaMovement().y)
						);
					}
					biteSoundDetected = false;
					useFishingRod(client, rodHand, -1);
					actionBarParser.reset();
					transitionTo(State.IN_MINIGAME);
				}
			}
			case IN_MINIGAME -> {
				stateTicks++;
				if (stateTicks >= MINIGAME_FAILSAFE_TICKS) {
					AutoFishMod.LOGGER.warn("IN_MINIGAME failsafe triggered after {} ticks; moving to COOLDOWN.", stateTicks);
					actionBarParser.reset();
					enterCooldown();
				}
			}
			case COOLDOWN -> {
				stateTicks++;
				if (stateTicks >= currentCooldownTargetTicks) {
					transitionTo(State.CASTING);
				}
			}
		}
	}

	public void onSoundEvent(ClientboundSoundPacket packet) {
		try {
			if (!AutoFishMod.CONFIG.enabled || state != State.WAITING_FOR_BITE || packet == null) {
				return;
			}
			if (!packet.getSound().value().location().equals(SoundEvents.FISHING_BOBBER_SPLASH.location())) {
				return;
			}
			Minecraft client = Minecraft.getInstance();
			if (client.player == null || client.player.fishing == null) {
				return;
			}
			double distSq = client.player.fishing.distanceToSqr(packet.getX(), packet.getY(), packet.getZ());
			if (distSq <= BITE_SOUND_MAX_DIST_SQ) {
				biteSoundDetected = true;
			}
		} catch (Exception e) {
			AutoFishMod.LOGGER.warn("Error handling sound packet in AutoFisher", e);
		}
	}

	public void onActionBarMessage(Component message) {
		try {
			AutoFishConfig config = AutoFishMod.CONFIG;
			if (!config.enabled || state != State.IN_MINIGAME || message == null) {
				return;
			}
			boolean clickAllowed = stateTicks >= MINIGAME_START_DEBOUNCE_TICKS;
			if (actionBarParser.parseAndCheckHit(message, config.debugLogging, clickAllowed, config.minigameTargetPosition)) {
				Minecraft client = Minecraft.getInstance();
				if (client.player != null && client.gameMode != null) {
					InteractionHand rodHand = findAnyRodHand(client.player);
					if (rodHand != null) {
						useFishingRod(client, rodHand, actionBarParser.getLastCursorIndex());
						actionBarParser.reset();
						enterCooldown();
					}
				}
			}
		} catch (Exception e) {
			AutoFishMod.LOGGER.warn("Error handling Action Bar message in AutoFisher", e);
		}
	}

	public void resetToIdle() {
		state = State.IDLE;
		stateTicks = 0;
		biteSoundDetected = false;
		lastOpenWaterStatus = null;
		openWaterCheckedThisCast = false;
		actionBarParser.reset();
	}

	private void enterCooldown() {
		AutoFishConfig config = AutoFishMod.CONFIG;
		int extra = config.randomExtraDelayTicks > 0 ? random.nextInt(config.randomExtraDelayTicks + 1) : 0;
		currentCooldownTargetTicks = config.baseRecastDelayTicks + extra;
		if (config.debugLogging) {
			AutoFishMod.LOGGER.info(
					"[AutoFisher Debug] Entering COOLDOWN for {} ticks (base={}, extra={})",
					currentCooldownTargetTicks,
					config.baseRecastDelayTicks,
					extra
			);
		}
		transitionTo(State.COOLDOWN);
	}

	private void transitionTo(State nextState) {
		this.state = nextState;
		this.stateTicks = 0;
		this.biteSoundDetected = false;
	}

	private InteractionHand ensureUsableRod(LocalPlayer player) {
		AutoFishConfig config = AutoFishMod.CONFIG;

		if (isRodUsable(player.getMainHandItem(), config)) {
			return InteractionHand.MAIN_HAND;
		}
		if (isRodUsable(player.getOffhandItem(), config)) {
			return InteractionHand.OFF_HAND;
		}

		if (config.multiRod) {
			for (int slot = 0; slot < 9; slot++) {
				ItemStack candidate = player.getInventory().getItem(slot);
				if (isRodUsable(candidate, config)) {
					player.getInventory().setSelectedSlot(slot);
					player.sendSystemMessage(
							Component.literal("[AutoFisher] Gewisseld naar hengel in slot " + (slot + 1) + ".")
									.withStyle(ChatFormatting.AQUA)
					);
					AutoFishMod.LOGGER.info("MultiRod switched to hotbar slot {}", slot + 1);
					return InteractionHand.MAIN_HAND;
				}
			}
		}

		config.enabled = false;
		config.save();
		resetToIdle();
		player.sendSystemMessage(
				Component.literal("[AutoFisher] Uitgeschakeld: geen bruikbare hengels meer in hotbar.")
						.withStyle(ChatFormatting.RED)
		);
		AutoFishMod.LOGGER.info("AutoFisher disabled: no usable fishing rods remaining.");
		return null;
	}

	private static boolean isRodUsable(ItemStack stack, AutoFishConfig config) {
		if (stack == null || stack.isEmpty() || !stack.is(Items.FISHING_ROD)) {
			return false;
		}
		if (config.breakProtection && stack.isDamageableItem()) {
			int remaining = stack.getMaxDamage() - stack.getDamageValue();
			return remaining > config.minDurability;
		}
		return true;
	}

	private static InteractionHand findAnyRodHand(LocalPlayer player) {
		if (player.getMainHandItem().is(Items.FISHING_ROD)) {
			return InteractionHand.MAIN_HAND;
		}
		if (player.getOffhandItem().is(Items.FISHING_ROD)) {
			return InteractionHand.OFF_HAND;
		}
		return null;
	}

	private void useFishingRod(Minecraft client, InteractionHand hand, int cursorIndex) {
		if (client.player == null || client.gameMode == null) {
			return;
		}
		if (AutoFishMod.CONFIG.debugLogging) {
			AutoFishMod.LOGGER.info(
					"[AutoFisher Debug] Sending RIGHT_CLICK in state={} at cursorIndex={}",
					state,
					cursorIndex
			);
		}
		client.gameMode.useItem(client.player, hand);
		client.player.swing(hand);
	}
}
