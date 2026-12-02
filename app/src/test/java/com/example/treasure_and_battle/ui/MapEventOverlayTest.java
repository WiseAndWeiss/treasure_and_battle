package com.example.treasure_and_battle.ui;

import android.graphics.Point;
import android.view.View;
import android.widget.FrameLayout;

import com.amap.api.maps.AMap;
import com.amap.api.maps.Projection;
import com.amap.api.maps.model.Circle;
import com.amap.api.maps.model.CircleOptions;
import com.amap.api.maps.model.LatLng;
import com.example.treasure_and_battle.manager.event.EventManager.MapEvent;
import com.example.treasure_and_battle.model.event.EventConfig;
import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class MapEventOverlayTest {
    @Test
    public void cameraMovesUpdateOneExistingIconAndCircle() {
        AMap map = mock(AMap.class);
        Projection projection = mock(Projection.class);
        Circle circle = mock(Circle.class);
        when(map.getProjection()).thenReturn(projection);
        when(map.addCircle(any(CircleOptions.class))).thenReturn(circle);
        when(projection.toScreenLocation(any(LatLng.class))).thenReturn(new Point(100, 100), new Point(125, 100));
        FrameLayout icons = new FrameLayout(RuntimeEnvironment.getApplication());
        MapEventOverlay overlay = new MapEventOverlay(map, icons);
        EventConfig.EventItem style = style(EventType.BATTLE, 70);

        MapEvent event = mock(MapEvent.class);
        when(event.id()).thenReturn(1L);
        when(event.position()).thenReturn(new GeoPoint(39.9, 116.4));
        when(event.definition()).thenReturn(style);
        overlay.sync(Collections.singletonList(event));
        View icon = icons.getChildAt(0);
        float initialX = icon.getTranslationX();
        overlay.updatePositions();

        assertSame(icon, icons.getChildAt(0));
        assertEquals(1, icons.getChildCount());
        assertEquals(initialX + 25, icon.getTranslationX(), 0.01);
        verify(map, times(1)).addCircle(any(CircleOptions.class));
        verify(circle, times(1)).setRadius(70);

        when(event.definition()).thenReturn(style(EventType.BENEFIT, 20));
        overlay.sync(Collections.singletonList(event));
        assertSame(icon, icons.getChildAt(0));
        verify(circle, times(1)).setRadius(20);

        overlay.sync(Collections.emptyList());
        assertEquals(0, icons.getChildCount());
        verify(circle, times(1)).remove();
    }

    private static EventConfig.EventItem style(EventType category, int radius) {
        EventConfig.EventItem style = new EventConfig.EventItem();
        style.setType(category.name());
        style.setRadius(radius);
        style.setStrokeColor("#FFF00000");
        style.setFillColor("#30FF0000");
        return style;
    }

}
