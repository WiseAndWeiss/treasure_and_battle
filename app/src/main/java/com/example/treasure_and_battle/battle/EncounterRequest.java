package com.example.treasure_and_battle.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Ordered monster selection captured at the entrance to a battle. A level of zero uses template levels. */
public final class EncounterRequest {
    private final List<Integer> templateIds;
    private final int scalingLevel;
    private final BattleContext.SurpriseDirection surprise;

    public EncounterRequest(List<Integer> templateIds, int scalingLevel,
                            BattleContext.SurpriseDirection surprise) {
        this.surprise = Objects.requireNonNull(surprise);
        if (templateIds.isEmpty() || scalingLevel < 0
                || (surprise != BattleContext.SurpriseDirection.NONE && templateIds.size() != 1)) {
            throw new IllegalArgumentException("Invalid encounter templates or scaling level");
        }
        List<Integer> copy = new ArrayList<>(templateIds.size());
        for (Integer id : templateIds) {
            if (id == null || id <= 0) throw new IllegalArgumentException("Invalid monster template ID");
            copy.add(id);
        }
        this.templateIds = Collections.unmodifiableList(copy);
        this.scalingLevel = scalingLevel;
    }

    public static EncounterRequest single(int templateId, BattleContext.SurpriseDirection surprise) {
        return new EncounterRequest(Collections.singletonList(templateId), 0, surprise);
    }

    public List<Integer> templateIds() { return templateIds; }
    public int scalingLevel() { return scalingLevel; }
    public BattleContext.SurpriseDirection surprise() { return surprise; }
}
