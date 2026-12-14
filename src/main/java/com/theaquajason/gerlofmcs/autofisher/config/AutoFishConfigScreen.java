package com.theaquajason.gerlofmcs.autofisher.config;

import com.theaquajason.gerlofmcs.autofisher.AutoFishMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * In-game configuration screen accessible via Mod Menu or keybind.
 */
public class AutoFishConfigScreen extends Screen {
	private final Screen parent;
	private ConfigList list;

	public AutoFishConfigScreen(Screen parent) {
		super(Component.literal("GerlofMC's AutoFisher Instellingen"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		AutoFishConfig config = AutoFishMod.CONFIG;

		this.list = new ConfigList(this.minecraft, this.width, this.height - 68, 32, 26);
		this.addRenderableWidget(this.list);

		// 1. Algemeen (General)
		this.list.addCategory("Algemeen (General)");
		this.list.addToggle(
				"Mod Enabled",
				"Schakel de AutoFisher in of uit (ook via de K-keybind).",
				config.enabled,
				val -> {
					config.enabled = val;
					if (!val) {
						AutoFishMod.STATE_MACHINE.resetToIdle();
					}
				}
		);
		this.list.addToggle(
				"Show HUD Status",
				"Toon een subtiele status-HUD linksboven wanneer AutoFisher actief is.",
				config.showHudStatus,
				val -> config.showHudStatus = val
		);
		this.list.addToggle(
				"Debug Logging",
				"Log uitgebreide Action Bar JSON en cursorbewegingen naar latest.log.",
				config.debugLogging,
				val -> config.debugLogging = val
		);

		// 2. Hengel & Bescherming (Rod Management)
		this.list.addCategory("Hengel & Bescherming (Rod Management)");
		this.list.addToggle(
				"MultiRod",
				"Wissel automatisch naar een andere geldige hengel in je hotbar (slots 1-9).",
				config.multiRod,
				val -> config.multiRod = val
		);
		this.list.addToggle(
				"Break Protection",
				"Voorkom dat je hengel breekt door te stoppen of te wisselen onder de minimum durability.",
				config.breakProtection,
				val -> config.breakProtection = val
		);
		this.list.addSlider(
				"Minimum Durability",
				"Minimale resterende durability voordat een hengel wordt overgeslagen (1 - 60).",
				1,
				60,
				config.minDurability,
				val -> Component.literal("Minimum Durability: " + val),
				val -> config.minDurability = val
		);

		// 3. Timing & Vertraging (Delays & Anti-Detect)
		this.list.addCategory("Timing & Vertraging (Delays & Anti-Detect)");
		this.list.addSlider(
				"Recast Delay",
				"Basis-wachttijd in ticks na het binnenhalen voordat opnieuw wordt uitgeworpen (5 - 100).",
				5,
				100,
				config.baseRecastDelayTicks,
				val -> Component.literal("Recast Delay: " + val + " ticks"),
				val -> config.baseRecastDelayTicks = val
		);
		this.list.addSlider(
				"Random Extra Delay",
				"Willekeurige extra vertraging (jitter) bovenop de basis-delay (0 - 60 ticks).",
				0,
				60,
				config.randomExtraDelayTicks,
				val -> Component.literal("Random Extra Delay: " + val + " ticks"),
				val -> config.randomExtraDelayTicks = val
		);
		this.list.addCycle(
				"Minigame Target Offset",
				"Bepaal op welk vakje bij het teruggaan (rechts -> links) wordt geklikt.",
				AutoFishConfig.MinigameTargetPosition.values(),
				config.minigameTargetPosition,
				AutoFishConfig.MinigameTargetPosition::getDisplayName,
				val -> config.minigameTargetPosition = val
		);

		// 4. Open Water Detection
		this.list.addCategory("Open Water Detection");
		this.list.addToggle(
				"Enable Open Water Check",
				"Controleer de 5x4x5 open-water voorwaarden rond de dobber voor treasure loot.",
				config.enableOpenWaterCheck,
				val -> config.enableOpenWaterCheck = val
		);
		this.list.addToggle(
				"Warn in Chat",
				"Stuur een waarschuwing in de chat als de dobber niet in open water ligt.",
				config.warnOpenWater,
				val -> config.warnOpenWater = val
		);
		this.list.addToggle(
				"Pause outside Open Water",
				"Pauzeer AutoFisher automatisch zodra de dobber buiten open water landt.",
				config.pauseOutsideOpenWater,
				val -> config.pauseOutsideOpenWater = val
		);

		int footerY = this.height - 28;
		this.addRenderableWidget(Button.builder(
						Component.literal("Reset Defaults"),
						btn -> {
							AutoFishMod.CONFIG.resetDefaults();
							AutoFishMod.STATE_MACHINE.resetToIdle();
							this.rebuildWidgets();
						})
				.bounds(this.width / 2 - 154, footerY, 150, 20)
				.build());

		this.addRenderableWidget(Button.builder(
						Component.literal("Opslaan & Sluiten"),
						btn -> this.onClose())
				.bounds(this.width / 2 + 4, footerY, 150, 20)
				.build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		AutoFishMod.CONFIG.save();
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(this.parent);
		}
	}

	private final class ConfigList extends ContainerObjectSelectionList<ConfigEntry> {
		ConfigList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
			super(minecraft, width, height, y, itemHeight);
		}

		@Override
		public int getRowWidth() {
			return 310;
		}

		void addCategory(String title) {
			addEntry(new CategoryEntry(title));
		}

		void addToggle(String label, String tooltipText, boolean initial, java.util.function.Consumer<Boolean> setter) {
			CycleButton<Boolean> button = CycleButton.onOffBuilder(initial)
					.withTooltip(v -> Tooltip.create(Component.literal(tooltipText)))
					.create(0, 0, 300, 20, Component.literal(label), (btn, val) -> setter.accept(val));
			addEntry(new WidgetEntry(button));
		}

		<T> void addCycle(
				String label,
				String tooltipText,
				T[] values,
				T initial,
				java.util.function.Function<T, Component> nameFn,
				java.util.function.Consumer<T> setter
		) {
			CycleButton<T> button = CycleButton.builder(nameFn, initial)
					.withValues(values)
					.withTooltip(v -> Tooltip.create(Component.literal(tooltipText)))
					.create(0, 0, 300, 20, Component.literal(label), (btn, val) -> setter.accept(val));
			addEntry(new WidgetEntry(button));
		}

		void addSlider(
				String label,
				String tooltipText,
				int min,
				int max,
				int initial,
				IntFunction<Component> labelFormatter,
				IntConsumer setter
		) {
			IntSlider slider = new IntSlider(0, 0, 300, 20, min, max, initial, labelFormatter, setter);
			slider.setTooltip(Tooltip.create(Component.literal(tooltipText)));
			addEntry(new WidgetEntry(slider));
		}
	}

	private abstract static class ConfigEntry extends ContainerObjectSelectionList.Entry<ConfigEntry> {
	}

	private final class CategoryEntry extends ConfigEntry {
		private final Component title;

		CategoryEntry(String title) {
			this.title = Component.literal(title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			int centerX = this.getContentX() + this.getContentWidth() / 2;
			int textY = this.getContentY() + (this.getContentHeight() - AutoFishConfigScreen.this.font.lineHeight) / 2 + 2;
			graphics.centeredText(AutoFishConfigScreen.this.font, this.title, centerX, textY, 0xFFFFFFFF);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of();
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of();
		}
	}

	private static final class WidgetEntry extends ConfigEntry {
		private final AbstractWidget widget;

		WidgetEntry(AbstractWidget widget) {
			this.widget = widget;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			this.widget.setX(this.getContentX() + (this.getContentWidth() - this.widget.getWidth()) / 2);
			this.widget.setY(this.getContentY() + (this.getContentHeight() - this.widget.getHeight()) / 2);
			this.widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(this.widget);
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(this.widget);
		}
	}

	private static final class IntSlider extends AbstractSliderButton {
		private final int min;
		private final int max;
		private final IntFunction<Component> labelFormatter;
		private final IntConsumer setter;

		IntSlider(
				int x,
				int y,
				int width,
				int height,
				int min,
				int max,
				int initial,
				IntFunction<Component> labelFormatter,
				IntConsumer setter
		) {
			super(x, y, width, height, labelFormatter.apply(initial), normalize(initial, min, max));
			this.min = min;
			this.max = max;
			this.labelFormatter = labelFormatter;
			this.setter = setter;
			updateMessage();
		}

		private static double normalize(int value, int min, int max) {
			if (max <= min) {
				return 0.0;
			}
			return Math.max(0.0, Math.min(1.0, (double) (value - min) / (double) (max - min)));
		}

		private int currentInt() {
			return (int) Math.round(min + this.value * (max - min));
		}

		@Override
		protected void updateMessage() {
			this.setMessage(labelFormatter.apply(currentInt()));
		}

		@Override
		protected void applyValue() {
			setter.accept(currentInt());
		}
	}
}
