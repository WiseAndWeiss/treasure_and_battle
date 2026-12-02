package com.example.treasure_and_battle.manager.item;

import com.example.treasure_and_battle.manager.game.SaveTypeRegistry;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.gem.GemItem;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;

/** Persists item subtypes with stable IDs and reads the class-name aliases from older saves. */
public class ItemTypeAdapterFactory implements TypeAdapterFactory {
    private static final SaveTypeRegistry<Item> TYPES = new SaveTypeRegistry<>();

    static {
        TYPES.register("equipment", "EquipItem", EquipItem.class);
        TYPES.register("consumable", "ConsumableItem", ConsumableItem.class);
        TYPES.register("material", "MaterialItem", MaterialItem.class);
        TYPES.register("gem", "GemItem", GemItem.class);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
        Class<?> rawType = type.getRawType();
        if (rawType != Item.class) {
            return null;
        }
        return (TypeAdapter<T>) TYPES.adapter(gson, rawType);
    }
}
