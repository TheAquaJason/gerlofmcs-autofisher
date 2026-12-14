package com.theaquajason.gerlofmcs.autofisher;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.theaquajason.gerlofmcs.autofisher.config.AutoFishConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.Optional;

/**
 * Parses Action Bar {@link Component} messages during the fishing minigame,
 * tracks the dark-green target zone indices, and detects when the bright-green
 * moving cursor enters the target zone.
 */
public class ActionBarParser {
	private int minTargetIndex = Integer.MAX_VALUE;
	private int maxTargetIndex = Integer.MIN_VALUE;
	private int previousCursorIndex = -1;
	private int lastCursorIndex = -1;
	private boolean isMovingLeft = false;
	private boolean hasClickedInMinigame = false;
	private boolean hasLoggedCurrentMinigame = false;

	/**
	 * Resets per-minigame state (target zone bounds, cursor direction, and debug/click flags).
	 */
	public void reset() {
		this.minTargetIndex = Integer.MAX_VALUE;
		this.maxTargetIndex = Integer.MIN_VALUE;
		this.previousCursorIndex = -1;
		this.lastCursorIndex = -1;
		this.isMovingLeft = false;
		this.hasClickedInMinigame = false;
		this.hasLoggedCurrentMinigame = false;
	}

	public int getLastCursorIndex() {
		return lastCursorIndex;
	}

	/**
	 * Parses the incoming Action Bar component, tracks left/right cursor direction,
	 * and returns {@code true} ONLY when the cursor is moving right-to-left inside
	 * the remembered dark-green target zone, {@code clickAllowed} is true, and no
	 * click has been sent yet in this minigame.
	 */
	public boolean parseAndCheckHit(
			Component message,
			boolean debugMode,
			boolean clickAllowed,
			AutoFishConfig.MinigameTargetPosition targetPos
	) {
		try {
			if (message == null) {
				return false;
			}

			boolean shouldLogDebug = debugMode && !hasLoggedCurrentMinigame;
			if (shouldLogDebug) {
				String json = ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, message)
						.result()
						.map(JsonElement::toString)
						.orElseGet(message::toString);
				AutoFishMod.LOGGER.info("[AutoFisher Debug] ActionBar JSON: {}", json);
				hasLoggedCurrentMinigame = true;
			}

			ParseState state = new ParseState(shouldLogDebug);

			message.visit((style, content) -> {
				parseStyledSegment(style, content, state);
				return Optional.empty();
			}, Style.EMPTY);

			if (shouldLogDebug) {
				AutoFishMod.LOGGER.info(
						"[AutoFisher Debug] Parsed chars={} cursorIdx={} frameTarget=[{}, {}] breakdown=[{}]",
						state.charIndex,
						state.cursorIndex,
						state.frameMinTarget,
						state.frameMaxTarget,
						state.debugBreakdown
				);
			}

			if (state.frameMinTarget <= state.frameMaxTarget) {
				minTargetIndex = Math.min(minTargetIndex, state.frameMinTarget);
				maxTargetIndex = Math.max(maxTargetIndex, state.frameMaxTarget);
			}

			if (state.cursorIndex != -1) {
				int prev = previousCursorIndex;
				if (prev != -1) {
					if (state.cursorIndex > prev) {
						isMovingLeft = false;
					} else if (state.cursorIndex < prev) {
						isMovingLeft = true;
					}
				}
				previousCursorIndex = state.cursorIndex;
				lastCursorIndex = state.cursorIndex;

				if (debugMode && prev != -1 && prev != state.cursorIndex) {
					AutoFishMod.LOGGER.info(
							"[AutoFisher Debug] Cursor moved: prev={} -> curr={} (movingLeft={}, target=[{}, {}])",
							prev,
							state.cursorIndex,
							isMovingLeft,
							minTargetIndex,
							maxTargetIndex
					);
				}
			}

			int desiredClickIndex = Integer.MIN_VALUE;
			if (minTargetIndex <= maxTargetIndex) {
				AutoFishConfig.MinigameTargetPosition pos = targetPos != null
						? targetPos
						: AutoFishConfig.MinigameTargetPosition.RIGHT;
				desiredClickIndex = switch (pos) {
					case RIGHT -> maxTargetIndex;
					case CENTER -> (minTargetIndex + maxTargetIndex) / 2;
					case LEFT -> minTargetIndex;
				};
			}

			boolean hit = clickAllowed
					&& !hasClickedInMinigame
					&& isMovingLeft
					&& state.cursorIndex != -1
					&& minTargetIndex <= maxTargetIndex
					&& state.cursorIndex >= minTargetIndex
					&& state.cursorIndex <= desiredClickIndex;

			if (hit) {
				hasClickedInMinigame = true;
				if (debugMode) {
					AutoFishMod.LOGGER.info(
							"[AutoFisher Debug] HIT (movingLeft=true)! cursorIndex={} desiredMax={} targetRange=[{}, {}]",
							state.cursorIndex,
							desiredClickIndex,
							minTargetIndex,
							maxTargetIndex
					);
				}
			}

			return hit;
		} catch (Exception e) {
			AutoFishMod.LOGGER.warn("Failed to parse Action Bar message safely", e);
			return false;
		}
	}

	private static void parseStyledSegment(Style style, String content, ParseState state) {
		if (content == null || content.isEmpty()) {
			return;
		}

		TextColor styleColor = style.getColor();
		Integer baseRgb = styleColor != null ? styleColor.getValue() : null;
		Integer currentRgb = baseRgb;

		int len = content.length();
		for (int i = 0; i < len; i++) {
			char c = content.charAt(i);

			// Handle legacy '§' formatting codes embedded in literal text
			if ((c == '\u00A7' || c == '&') && i + 1 < len) {
				char code = Character.toLowerCase(content.charAt(i + 1));
				if (code == 'x' && i + 13 < len) {
					Integer hexRgb = parseSpigotHex(content, i);
					if (hexRgb != null) {
						currentRgb = hexRgb;
						i += 13;
						continue;
					}
				}
				if (code == 'r') {
					currentRgb = baseRgb;
					i++;
					continue;
				}
				ChatFormatting formatting = ChatFormatting.getByCode(code);
				if (formatting != null) {
					TextColor legacyColor = TextColor.fromLegacyFormat(formatting);
					if (legacyColor != null) {
						currentRgb = legacyColor.getValue();
					}
					i++;
					continue;
				}
			}

			int idx = state.charIndex++;
			if (currentRgb != null) {
				int r = (currentRgb >> 16) & 0xFF;
				int g = (currentRgb >> 8) & 0xFF;
				int b = currentRgb & 0xFF;

				if (state.debugBreakdown != null) {
					if (!state.debugBreakdown.isEmpty()) {
						state.debugBreakdown.append(", ");
					}
					state.debugBreakdown.append(idx)
							.append(":'")
							.append(c)
							.append("'(#")
							.append(String.format("%06X", currentRgb & 0xFFFFFF))
							.append(")");
				}

				int greenDominance = g - Math.max(r, b);
				// Bright green moving cursor
				if (g > 180 && r < 120 && greenDominance > 30) {
					if (greenDominance > state.bestCursorDominance) {
						state.bestCursorDominance = greenDominance;
						state.cursorIndex = idx;
					}
				} else if (g >= 80 && g <= 180 && r < 80 && greenDominance > 30) {
					// Dark green target zone
					state.frameMinTarget = Math.min(state.frameMinTarget, idx);
					state.frameMaxTarget = Math.max(state.frameMaxTarget, idx);
				}
			}
		}
	}

	private static Integer parseSpigotHex(String content, int startIndex) {
		// Format: §x§R§R§G§G§B§B (14 chars total)
		if (startIndex + 13 >= content.length()) {
			return null;
		}
		StringBuilder hex = new StringBuilder(6);
		for (int offset = 2; offset <= 12; offset += 2) {
			char prefix = content.charAt(startIndex + offset);
			if (prefix != '\u00A7' && prefix != '&') {
				return null;
			}
			char digit = content.charAt(startIndex + offset + 1);
			if (Character.digit(digit, 16) == -1) {
				return null;
			}
			hex.append(digit);
		}
		try {
			return Integer.parseInt(hex.toString(), 16);
		} catch (NumberFormatException ignored) {
			return null;
		}
	}

	private static final class ParseState {
		int charIndex = 0;
		int cursorIndex = -1;
		int bestCursorDominance = Integer.MIN_VALUE;
		int frameMinTarget = Integer.MAX_VALUE;
		int frameMaxTarget = Integer.MIN_VALUE;
		final StringBuilder debugBreakdown;

		ParseState(boolean collectDebug) {
			this.debugBreakdown = collectDebug ? new StringBuilder() : null;
		}
	}
}
