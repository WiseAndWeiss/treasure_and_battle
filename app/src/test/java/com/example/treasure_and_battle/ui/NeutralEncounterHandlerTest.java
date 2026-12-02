package com.example.treasure_and_battle.ui;

import android.view.View;

import com.example.treasure_and_battle.battle.BattleContext.SurpriseDirection;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.event.EventUICallback;
import com.example.treasure_and_battle.event.handler.CursedChestHandler;
import com.example.treasure_and_battle.event.handler.MonsterCampHandler;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class NeutralEncounterHandlerTest {
    @Test
    public void restingMonsterCanBeLeftWithoutLaunchingEncounter() {
        EventUICallback ui = mock(EventUICallback.class);
        new MonsterCampHandler(ui).build();
        click(ui, "悄悄离开");
        verify(ui).switchToForwardButton();
        verify(ui, never()).launchBattle(any());
        verify(ui, never()).getGuardTemplateId();
    }

    @Test
    public void monsterCampSurpriseUsesTheSelectedGuardian() {
        EventUICallback ui = mock(EventUICallback.class);
        when(ui.getGuardTemplateId()).thenReturn(1001);
        new MonsterCampHandler(ui).build();
        click(ui, "偷袭怪物");
        ArgumentCaptor<EncounterRequest> request = ArgumentCaptor.forClass(EncounterRequest.class);
        verify(ui).launchBattle(request.capture());
        assertEquals(List.of(1001), request.getValue().templateIds());
        assertEquals(SurpriseDirection.PLAYER_SURPRISE, request.getValue().surprise());
    }

    @Test
    public void cursedChestPreparesMonsterSurpriseWithoutLaunchingUntilConfirmed() {
        EventUICallback ui = mock(EventUICallback.class);
        when(ui.getGuardTemplateId()).thenReturn(1001);
        when(ui.getContext()).thenReturn(RuntimeEnvironment.getApplication());
        new CursedChestHandler(ui).build();
        click(ui, "打开宝箱");
        ArgumentCaptor<EncounterRequest> request = ArgumentCaptor.forClass(EncounterRequest.class);
        verify(ui).switchToBattleButton(request.capture());
        verify(ui, never()).launchBattle(any());
        assertEquals(List.of(1001), request.getValue().templateIds());
        assertEquals(SurpriseDirection.MONSTER_SURPRISE, request.getValue().surprise());
    }

    private static void click(EventUICallback ui, String label) {
        ArgumentCaptor<View.OnClickListener> action = ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(ui).addButton(eq(label), anyInt(), action.capture());
        action.getValue().onClick(null);
    }
}
