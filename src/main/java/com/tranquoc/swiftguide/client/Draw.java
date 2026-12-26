package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.SwiftGuide;
import com.tranquoc.swiftguide.data.Drop;
import java.util.List;
import java.util.Locale;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

final class Draw {
	static final int WIDTH = 166;
	static final int CELL_WIDTH = 55;
	static final int CELL_HEIGHT = 20;
	static final int TEXT = 0xFF404040;
	static final int FAINT = 0xFF707070;

	private Draw() {}

	static Font font() {
		return Minecraft.getInstance().font;
	}

	static Component tr(String key, Object... args) {
		return Component.translatable("swiftguide." + key, args);
	}

	// ---- Lưới đồ rơi: ô vật phẩm, bên cạnh là số lượng và tỉ lệ ----

	static void dropSlots(IRecipeLayoutBuilder builder, List<Drop> drops, int x, int y, int columns) {
		for (int i = 0; i < drops.size(); i++) {
			Drop drop = drops.get(i);
			builder.addSlot(role(drop), x + i % columns * CELL_WIDTH + 1, y + i / columns * CELL_HEIGHT + 1).setStandardSlotBackground().add(drop.item())
					.addRichTooltipCallback((view, tooltip) -> dropTooltip(tooltip, drop));
		}
	}

	// Rương đặt tên riêng chỉ là nhãn "kho báu": không để tra Rương lại ra hàng loạt trang đào đá.
	static RecipeIngredientRole role(Drop drop) {
		return drop.item().is(Items.CHEST) && drop.item().has(DataComponents.CUSTOM_NAME) ? RecipeIngredientRole.RENDER_ONLY : RecipeIngredientRole.OUTPUT;
	}

	static void dropTexts(GuiGraphicsExtractor graphics, List<Drop> drops, int x, int y, int columns) {
		for (int i = 0; i < drops.size(); i++) {
			Drop drop = drops.get(i);
			int left = x + i % columns * CELL_WIDTH + 20;
			int top = y + i / columns * CELL_HEIGHT;
			graphics.text(font(), range(drop.min(), drop.max()) + (hasCondition(drop.notes()) ? "*" : ""), left, top + 1, TEXT, false);
			graphics.text(font(), percent(drop.chance()), left, top + 10, FAINT, false);
		}
	}

	static void dropTooltip(ITooltipBuilder tooltip, Drop drop) {
		tooltip.add(tr("tooltip.count", range(drop.min(), drop.max())).copy().withStyle(ChatFormatting.GRAY));
		tooltip.add(tr("tooltip.chance", percent(drop.chance())).copy().withStyle(ChatFormatting.GRAY));
		notes(tooltip, drop.notes());
	}

	static void notes(ITooltipBuilder tooltip, List<Component> notes) {
		for (Component note : notes) {
			tooltip.add(Component.literal("• ").append(note).withStyle(isHint(note) ? ChatFormatting.DARK_AQUA : ChatFormatting.GOLD));
		}
	}

	static boolean hasCondition(List<Component> notes) {
		return notes.stream().anyMatch(n -> !isHint(n));
	}

	private static boolean isHint(Component note) {
		return note.getContents() instanceof TranslatableContents t && t.getKey().startsWith("swiftguide.note.hint.");
	}

	static String range(int min, int max) {
		return min == max ? Integer.toString(min) : min + "–" + max;
	}

	static String percent(float chance) {
		double value = chance * 100.0;
		if (value >= 99.95) {
			return "100%";
		}
		return value < 0.001 ? "<0.001%" : String.format(Locale.ROOT, value >= 10.0 ? "%.0f%%" : value >= 1.0 ? "%.1f%%" : value >= 0.01 ? "%.2f%%" : "%.3f%%", value);
	}

	static String amount(double value) {
		return String.format(Locale.ROOT, value >= 10.0 ? "%.0f" : value >= 1.0 ? "%.1f" : "%.2f", value);
	}

	// ---- Chữ ----

	// Dài quá thì cắt bớt; cả câu nằm trong chú thích khi rê chuột.
	static void line(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		String full = text.getString();
		String fit = font().width(full) <= width ? full : font().plainSubstrByWidth(full, width - font().width("…")) + "…";
		graphics.text(font(), fit, x, y, color, false);
	}

	static void right(GuiGraphicsExtractor graphics, String text, int y) {
		graphics.text(font(), text, WIDTH - font().width(text), y, FAINT, false);
	}

	static boolean over(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	// ---- Tên ----

	// Bản dịch nếu có; không thì dựng từ tên file, kèm tên mod để biết của ai.
	static Component name(String kind, Identifier id) {
		String[] treasure = id.getPath().split("/");
		if (id.getNamespace().equals("mt") && treasure.length == 3 && Language.getInstance().has("swiftguide.treasure." + treasure[2])) {
			String place = treasure[1].replace('_', ' ');
			return Component.translatable("swiftguide.treasure." + treasure[2]).append(" · ")
					.append(Component.translatableWithFallback("swiftguide.treasure.place." + treasure[1], Character.toUpperCase(place.charAt(0)) + place.substring(1)));
		}
		String key = "swiftguide." + kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
		if (Language.getInstance().has(key)) {
			return Component.translatable(key);
		}
		String[] parts = id.getPath().split("/");
		StringBuilder text = new StringBuilder();
		for (int i = parts.length > 1 ? 1 : 0; i < parts.length; i++) {
			for (String word : parts[i].split("_")) {
				if (!word.isEmpty()) {
					text.append(text.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
				}
			}
		}
		String mod = FabricLoader.getInstance().getModContainer(id.getNamespace()).map(m -> m.getMetadata().getName()).orElse(id.getNamespace());
		return Component.literal(id.getNamespace().equals("minecraft") || id.getNamespace().equals(SwiftGuide.MOD_ID) ? text.toString() : text + " (" + mod + ")");
	}
}
