package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.client.Pages.Loot;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

final class LootCategory extends AbstractRecipeCategory<Loot> {
	static final int PER_PAGE = 18;
	private static final int DROPS_Y = 20;

	LootCategory(IGuiHelper gui) {
		super(Pages.LOOT, Draw.tr("category.loot"), gui.createDrawableItemLike(Items.CHEST), Draw.WIDTH, DROPS_Y + 6 * Draw.CELL_HEIGHT);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Loot page, IFocusGroup focuses) {
		builder.addSlot(RecipeIngredientRole.RENDER_ONLY, 1, 0).add(icon(page.loot().table().getPath()));
		Draw.dropSlots(builder, page.drops(), 0, DROPS_Y, 3);
	}

	@Override
	public void draw(Loot page, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		Draw.line(graphics, name(page), 21, 4, Draw.WIDTH - 43, Draw.TEXT);
		Draw.right(graphics, page.part().suffix(), 4);
		Draw.dropTexts(graphics, page.drops(), 0, DROPS_Y, 3);
	}

	@Override
	public void getTooltip(ITooltipBuilder tooltip, Loot page, IRecipeSlotsView slots, double mouseX, double mouseY) {
		if (Draw.over(mouseX, mouseY, 19, 0, Draw.WIDTH - 19, 16)) {
			tooltip.add(name(page));
		}
	}

	private static Component name(Loot page) {
		return Draw.name("loot", page.loot().table());
	}

	private static Item icon(String path) {
		if (path.contains("fishing")) {
			return Items.FISHING_ROD;
		}
		if (path.contains("barter")) {
			return Items.GOLD_INGOT;
		}
		if (path.startsWith("archaeology")) {
			return Items.BRUSH;
		}
		if (path.contains("trial_chambers/reward")) {
			return path.contains("ominous") ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY;
		}
		if (path.startsWith("spawners")) {
			return Items.TRIAL_SPAWNER;
		}
		if (path.contains("dispenser")) {
			return Items.DISPENSER;
		}
		if (path.contains("barrel")) {
			return Items.BARREL;
		}
		if (path.startsWith("trapped_chests")) {
			return Items.TRAPPED_CHEST;
		}
		if (path.startsWith("shulker")) {
			return Items.SHULKER_BOX;
		}
		if (path.startsWith("pots")) {
			return Items.DECORATED_POT;
		}
		if (path.contains("hero_of_the_village")) {
			return Items.EMERALD;
		}
		if (path.startsWith("shearing") || path.startsWith("harvest") || path.startsWith("carve")) {
			return Items.SHEARS;
		}
		if (path.startsWith("till")) {
			return Items.IRON_HOE;
		}
		return path.startsWith("gameplay") || path.startsWith("brush") ? Items.LEAD : Items.CHEST;
	}

	@Override
	public Identifier getIdentifier(Loot page) {
		return Pages.id(page);
	}
}
