package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.data.Drop;
import com.tranquoc.swiftguide.data.GuideData.Ore;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Items;

final class OreCategory extends AbstractRecipeCategory<Ore> {
	private static final int CHART_Y = 24;
	private static final int CHART_HEIGHT = 50;
	private static final int BIOME_Y = 87;
	private static final int DROPS_Y = 99;
	private static final int MAX_BLOCKS = 3;

	OreCategory(IGuiHelper gui) {
		super(Pages.ORES, Draw.tr("category.ores"), gui.createDrawableItemLike(Items.DIAMOND_ORE), Draw.WIDTH, DROPS_Y + 18);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Ore ore, IFocusGroup focuses) {
		for (int i = 0; i < Math.min(MAX_BLOCKS, ore.blocks().size()); i++) {
			builder.addInputSlot(i * 18 + 1, 1).setStandardSlotBackground().add(ore.blocks().get(i));
		}
		for (int i = 0; i < Math.min(9, ore.drops().size()); i++) {
			Drop drop = ore.drops().get(i);
			builder.addSlot(Draw.role(drop), i * 18 + 1, DROPS_Y + 1).setStandardSlotBackground().add(drop.item())
					.addRichTooltipCallback((view, tooltip) -> Draw.dropTooltip(tooltip, drop));
		}
	}

	private static int peak(Ore ore) {
		int best = 0;
		for (int i = 1; i < ore.perLayer().size(); i++) {
			if (ore.perLayer().get(i) > ore.perLayer().get(best)) {
				best = i;
			}
		}
		return best;
	}

	// Mỗi cột điểm ảnh ứng với một hay vài tầng.
	private static int layerAt(Ore ore, int column) {
		return Math.min(ore.perLayer().size() - 1, column * ore.perLayer().size() / Draw.WIDTH);
	}

	@Override
	public void draw(Ore ore, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		int x = Math.min(MAX_BLOCKS, ore.blocks().size()) * 18 + 4;
		int peak = peak(ore);
		Draw.line(graphics, dimension(ore.dimension()), x, 1, Draw.WIDTH - x, Draw.TEXT);
		Draw.line(graphics, Draw.tr("ore.peak", ore.minY() + peak), x, 11, Draw.WIDTH - x, Draw.TEXT);

		int bottom = CHART_Y + CHART_HEIGHT;
		graphics.fill(0, CHART_Y, Draw.WIDTH, bottom, 0xFF2B2B33);
		float max = ore.perLayer().get(peak);
		for (int column = 0; column < Draw.WIDTH; column++) {
			int layer = layerAt(ore, column);
			int height = Math.round(ore.perLayer().get(layer) / max * (CHART_HEIGHT - 3));
			boolean hovered = Draw.over(mouseX, mouseY, 0, CHART_Y, Draw.WIDTH, CHART_HEIGHT) && (int) mouseX == column;
			if (hovered) {
				graphics.fill(column, CHART_Y, column + 1, bottom, 0x60FFFFFF);
			}
			if (height > 0) {
				graphics.fill(column, bottom - height, column + 1, bottom, hovered ? 0xFFFFFFFF : 0xFF4FC3D9);
			}
		}
		// Vạch Y = 0
		if (ore.minY() < 0 && ore.minY() + ore.perLayer().size() > 0) {
			int zero = -ore.minY() * Draw.WIDTH / ore.perLayer().size();
			graphics.fill(zero, CHART_Y, zero + 1, bottom, 0x80FFD54F);
		}
		graphics.text(Draw.font(), "Y " + ore.minY(), 0, bottom + 2, Draw.FAINT, false);
		Draw.right(graphics, Integer.toString(ore.minY() + ore.perLayer().size() - 1), bottom + 2);
		Draw.line(graphics, biomes(ore), 0, BIOME_Y, Draw.WIDTH, Draw.TEXT);
	}

	@Override
	public void getTooltip(ITooltipBuilder tooltip, Ore ore, IRecipeSlotsView slots, double mouseX, double mouseY) {
		if (Draw.over(mouseX, mouseY, 0, CHART_Y, Draw.WIDTH, CHART_HEIGHT)) {
			int layer = layerAt(ore, (int) mouseX);
			tooltip.add(Component.literal("Y = " + (ore.minY() + layer)));
			tooltip.add(Draw.tr("ore.per_chunk", Draw.amount(ore.perLayer().get(layer))).copy().withStyle(ChatFormatting.GRAY));
			tooltip.add(Draw.tr("ore.total", Draw.amount(ore.perLayer().stream().mapToDouble(f -> f).sum())).copy().withStyle(ChatFormatting.GRAY));
			tooltip.add(Draw.tr("ore.estimate").copy().withStyle(ChatFormatting.DARK_GRAY));
			Draw.notes(tooltip, ore.notes());
		} else if (Draw.over(mouseX, mouseY, 0, BIOME_Y - 1, Draw.WIDTH, 11) && !ore.biomes().isEmpty()) {
			tooltip.add(Draw.tr(ore.allExcept() ? "ore.except" : "ore.only"));
			List<Identifier> biomes = ore.biomes();
			for (int i = 0; i < Math.min(20, biomes.size()); i++) {
				tooltip.add(Component.literal("• ").append(biome(biomes.get(i))).withStyle(ChatFormatting.GRAY));
			}
			if (biomes.size() > 20) {
				tooltip.add(Draw.tr("ore.more", biomes.size() - 20).copy().withStyle(ChatFormatting.DARK_GRAY));
			}
		}
	}

	private static Component biomes(Ore ore) {
		if (ore.biomes().isEmpty()) {
			return Draw.tr("ore.everywhere");
		}
		MutableComponent text = Draw.tr(ore.allExcept() ? "ore.except" : "ore.only").copy().append(" ");
		for (int i = 0; i < ore.biomes().size(); i++) {
			text.append(i == 0 ? "" : ", ").append(biome(ore.biomes().get(i)));
		}
		return text;
	}

	private static Component biome(Identifier id) {
		return Component.translatable(Util.makeDescriptionId("biome", id));
	}

	private static Component dimension(Identifier id) {
		return Draw.name("dimension", id);
	}

	@Override
	public Identifier getIdentifier(Ore ore) {
		return ore.id();
	}
}
