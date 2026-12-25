package com.github.NGoedix.videoplayer.replay.format;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Objects;

/**
 * What an item looks like, and nothing else about it: no name, lore or count.
 *
 * @param id    "minecraft:iron_sword"; "minecraft:air" for an empty slot
 * @param glint the enchanted shimmer
 * @param look  the components that change the picture (dye, trim, model, head...) as text, "" when there are none
 */
public record Gear(String id, boolean glint, String look) {

    public static final Gear NONE = new Gear("minecraft:air", false, "");

    private static final List<DataComponentType<?>> LOOKS = List.of(DataComponents.ITEM_MODEL, DataComponents.CUSTOM_MODEL_DATA,
            DataComponents.DYED_COLOR, DataComponents.TRIM, DataComponents.EQUIPPABLE, DataComponents.PROFILE,
            DataComponents.BANNER_PATTERNS, DataComponents.BASE_COLOR, DataComponents.POTION_CONTENTS,
            DataComponents.CHARGED_PROJECTILES, DataComponents.FIREWORK_EXPLOSION, DataComponents.MAP_COLOR,
            DataComponents.BLOCK_STATE, DataComponents.GLIDER);

    public boolean empty() {
        return id.equals(NONE.id);
    }

    /** True when both stacks give the same picture; cheap enough for every slot on every tick. */
    public static boolean looksSame(ItemStack a, ItemStack b) {
        if (a == b) return true;
        if (a.getItem() != b.getItem() || a.hasFoil() != b.hasFoil()) return false;
        for (DataComponentType<?> type : LOOKS) if (!Objects.equals(a.get(type), b.get(type))) return false;
        return true;
    }

    public static Gear of(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) return NONE;
        DataComponentPatch patch = stack.getComponentsPatch().forget(type -> !LOOKS.contains(type));
        String look = patch.isEmpty() ? "" : DataComponentPatch.CODEC
                .encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), patch).result().map(Tag::toString).orElse("");
        return new Gear(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.hasFoil(), look);
    }

    /**
     * A stack to draw. Anything this version or server does not know is left out rather than failing.
     *
     * @param registries of the level it is shown in; null gives the plain item
     */
    public ItemStack toStack(HolderLookup.Provider registries) {
        Identifier key = Identifier.tryParse(id);
        Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR);
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (!look.isEmpty() && registries != null) {
            try {
                DataComponentPatch.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(look))
                        .resultOrPartial().map(patch -> patch.forget(type -> !LOOKS.contains(type))).ifPresent(stack::applyComponents);
            } catch (Exception | StackOverflowError e) {
                // The text may come from somebody else's file, nested as deep as they like.
                stack = new ItemStack(item);
            }
        }
        if (glint != stack.hasFoil()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
        return stack;
    }
}
