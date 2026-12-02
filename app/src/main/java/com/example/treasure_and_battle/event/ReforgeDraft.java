package com.example.treasure_and_battle.event;

import com.example.treasure_and_battle.affix.BaseAffix;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.equip.EquipItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** A rolled replacement can be discarded. Only confirmation edits the still-selected item. */
public final class ReforgeDraft {
    private final int bagSlot;
    private final EquipItem equipment;
    private final int affixSlot;
    private final BaseAffix original;
    private final BaseAffix replacement;
    private final List<BaseAffix> preview;
    private boolean applied;

    private ReforgeDraft(int bagSlot, EquipItem equipment, int affixSlot,
                         BaseAffix original, BaseAffix replacement) {
        this.bagSlot = bagSlot;
        this.equipment = equipment;
        this.affixSlot = affixSlot;
        this.original = original;
        this.replacement = replacement;
        List<BaseAffix> shown = new ArrayList<>(equipment.getAffixes());
        shown.set(affixSlot, replacement);
        preview = Collections.unmodifiableList(shown);
    }

    public static ReforgeDraft roll(List<Item> bag, EquipItem equipment, int affixSlot,
                                    Function<EquipItem, ? extends BaseAffix> factory) {
        int bagSlot = -1;
        for (int i = 0; i < bag.size(); i++) {
            if (bag.get(i) == equipment) {
                bagSlot = i;
                break;
            }
        }
        List<BaseAffix> affixes = equipment.getAffixes();
        if (bagSlot < 0 || affixes == null || affixSlot < 0 || affixSlot >= affixes.size()) return null;
        BaseAffix original = affixes.get(affixSlot);
        if (original == null) return null;
        BaseAffix replacement = factory.apply(equipment);
        return replacement == null ? null : new ReforgeDraft(bagSlot, equipment, affixSlot, original, replacement);
    }

    public BaseAffix original() {
        return original;
    }

    public List<BaseAffix> previewAffixes() {
        return preview;
    }

    public boolean confirm(List<Item> bag) {
        List<BaseAffix> affixes = equipment.getAffixes();
        if (applied || bagSlot >= bag.size() || bag.get(bagSlot) != equipment || affixes == null
                || affixSlot >= affixes.size() || affixes.get(affixSlot) != original) return false;
        affixes.set(affixSlot, replacement);
        applied = true;
        return true;
    }
}
