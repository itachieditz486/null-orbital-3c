package dev.ravex.nullorbital.item;

import dev.ravex.nullorbital.NullOrbitalMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public final class ModItems {
	public static final String NULL_ROD_ID = "null_rod";
	public static Item NULL_ROD;

	private ModItems() {}

	public static void register() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(NullOrbitalMod.MOD_ID, NULL_ROD_ID));
		// durability(1) = default "exactly one use". /nullorbital give may raise it per stack via the uses setting.
		Item.Properties props = new Item.Properties()
				.durability(1)
				.rarity(Rarity.EPIC)
				.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
				.setId(key);
		NULL_ROD = Registry.register(BuiltInRegistries.ITEM, key, new NullRodItem(props));

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(group -> group.accept(NULL_ROD));
	}
}
