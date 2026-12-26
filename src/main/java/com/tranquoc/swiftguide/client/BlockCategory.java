package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.client.Pages.Block;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

final class BlockCategory extends AbstractRecipeCategory<Block> {
	static final int PER_PAGE = 9;
	private static final int DROPS_Y = 20;

	BlockCategory(IGuiHelper gui) {
		super(Pages.BLOCKS, Draw.tr("category.blocks"), gui.createDrawableItemLike(Items.IRON_PICKAXE), Draw.WIDTH, DROPS_Y + 3 * Draw.CELL_HEIGHT);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Block page, IFocusGroup focuses) {
		if (page.block().block().asItem() != Items.AIR) {
			builder.addInputSlot(1, 0).add(page.block().block().asItem());
		}
		Draw.dropSlots(builder, page.drops(), 0, DROPS_Y, 3);
	}

	@Override
	public void draw(Block page, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		int x = page.block().block().asItem() == Items.AIR ? 0 : 21;
		Draw.line(graphics, page.block().block().getName(), x, 4, Draw.WIDTH - 22 - x, Draw.TEXT);
		Draw.right(graphics, page.part().suffix(), 4);
		Draw.dropTexts(graphics, page.drops(), 0, DROPS_Y, 3);
	}

	@Override
	public Identifier getIdentifier(Block page) {
		return Pages.id(page);
	}
}
