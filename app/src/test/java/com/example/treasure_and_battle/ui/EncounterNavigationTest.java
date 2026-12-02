package com.example.treasure_and_battle.ui;

import android.content.Intent;
import android.os.Parcel;

import com.example.treasure_and_battle.battle.BattleContext.SurpriseDirection;
import com.example.treasure_and_battle.battle.EncounterRequest;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class EncounterNavigationTest {
    @Test
    public void orderedEncounterSurvivesActivityPayloadParceling() {
        List<Integer> ids = new ArrayList<>(List.of(1002, 1001, 1002));
        EncounterRequest request = new EncounterRequest(ids, 7, SurpriseDirection.NONE);
        ids.clear();
        EncounterRequest restored = parcelRoundTrip(request);
        assertEquals(List.of(1002, 1001, 1002), restored.templateIds());
        assertEquals(7, restored.scalingLevel());
        assertEquals(SurpriseDirection.NONE, restored.surprise());
    }

    @Test
    public void surpriseOnlyBelongsToTheIntentThatCarriesIt() {
        EncounterRequest reserved = EncounterRequest.single(1001, SurpriseDirection.MONSTER_SURPRISE);
        assertEquals(SurpriseDirection.MONSTER_SURPRISE, parcelRoundTrip(reserved).surprise());
        assertNull(EncounterNavigation.read(new Intent()));
        assertNull(EncounterNavigation.read(null));
        assertEquals(SurpriseDirection.PLAYER_SURPRISE,
                parcelRoundTrip(EncounterRequest.single(1003, SurpriseDirection.PLAYER_SURPRISE)).surprise());
    }

    @Test
    public void unsupportedEncounterShapesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new EncounterRequest(List.of(), 0, SurpriseDirection.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> EncounterRequest.single(0, SurpriseDirection.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> new EncounterRequest(List.of(1001, 1002), 0, SurpriseDirection.PLAYER_SURPRISE));
    }

    private static EncounterRequest parcelRoundTrip(EncounterRequest request) {
        Intent payload = EncounterNavigation.write(new Intent(), request);
        Parcel parcel = Parcel.obtain();
        try {
            payload.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);
            return EncounterNavigation.read(Intent.CREATOR.createFromParcel(parcel));
        } finally {
            parcel.recycle();
        }
    }
}
