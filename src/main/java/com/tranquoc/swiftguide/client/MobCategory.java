package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.client.Pages.Mob;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

final class MobCategory extends AbstractRecipeCategory<Mob> {
	static final int PER_PAGE = 8;
	private static final int DROPS_X = 56;
	private static final int DROPS_Y = 14;

	MobCategory(IGuiHelper gui) {
		super(Pages.MOBS, Draw.tr("category.mobs"), gui.createDrawableItemLike(Items.ROTTEN_FLESH), Draw.WIDTH, 98);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Mob page, IFocusGroup focuses) {
		SpawnEggItem.byId(page.mob().type()).ifPresent(egg -> builder.addInputSlot(18, 79).setStandardSlotBackground().add(egg.value()));
		Draw.dropSlots(builder, page.drops(), DROPS_X, DROPS_Y, 2);
	}

	@Override
	public void draw(Mob page, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		Draw.line(graphics, page.mob().type().getDescription(), 0, 0, Draw.WIDTH - 22, Draw.TEXT);
		Draw.right(graphics, page.part().suffix(), 0);
		EntityView.draw(graphics, page.mob().type(), page.mob().type(), e -> {}, 0, 12, 52, 64, mouseX, mouseY);
		Draw.dropTexts(graphics, page.drops(), DROPS_X, DROPS_Y, 2);
	}

	@Override
	public Identifier getIdentifier(Mob page) {
		return Pages.id(page);
	}
}
