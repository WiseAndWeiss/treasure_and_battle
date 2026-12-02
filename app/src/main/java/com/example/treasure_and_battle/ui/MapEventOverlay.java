package com.example.treasure_and_battle.ui;

import android.graphics.Point;
import android.graphics.PorterDuff;
import android.util.LongSparseArray;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.amap.api.maps.AMap;
import com.amap.api.maps.Projection;
import com.amap.api.maps.model.Circle;
import com.amap.api.maps.model.CircleOptions;
import com.amap.api.maps.model.LatLng;
import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.manager.event.EventManager.MapEvent;
import com.example.treasure_and_battle.model.event.EventConfig;
import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import java.util.List;

/** Reconciles domain event IDs with SDK circles and screen-space icons owned by one map view. */
final class MapEventOverlay {
    private static final class Marker {
        final LatLng position;
        final Circle circle;
        final ImageView icon;
        EventConfig.EventItem style;

        Marker(LatLng position, Circle circle, ImageView icon) {
            this.position = position;
            this.circle = circle;
            this.icon = icon;
        }

        void applyStyle(EventConfig.EventItem newStyle) {
            if (style == newStyle) return;
            style = newStyle;
            circle.setRadius(style.getRadius());
            circle.setStrokeColor(style.getStrokeColorInt());
            circle.setFillColor(style.getFillColorInt());
            icon.setImageResource(iconResource(style.category()));
            icon.setColorFilter(iconColor(style.category()), PorterDuff.Mode.SRC_IN);
        }
    }

    private final AMap map;
    private final FrameLayout icons;
    private final int iconSize;
    private final LongSparseArray<Marker> markers = new LongSparseArray<>();

    MapEventOverlay(AMap map, FrameLayout icons) {
        this.map = map;
        this.icons = icons;
        iconSize = Math.round(36 * icons.getResources().getDisplayMetrics().density);
    }

    void sync(List<MapEvent> events) {
        // The normal map has at most ten events. A small scan keeps removal allocation-free.
        for (int i = markers.size() - 1; i >= 0; i--) {
            long id = markers.keyAt(i);
            boolean present = false;
            for (int j = 0; j < events.size(); j++) {
                if (events.get(j).id() == id) {
                    present = true;
                    break;
                }
            }
            if (!present) remove(i);
        }
        for (MapEvent event : events) {
            Marker marker = markers.get(event.id());
            if (marker == null) {
                marker = add(event);
                if (marker == null) continue;
                markers.put(event.id(), marker);
            }
            marker.applyStyle(event.definition());
        }
        updatePositions();
    }

    private Marker add(MapEvent event) {
        LatLng position = toLatLng(event.position());
        Circle circle = map.addCircle(new CircleOptions().center(position).strokeWidth(4));
        if (circle == null) return null;
        ImageView icon = new ImageView(icons.getContext());
        icons.addView(icon, new FrameLayout.LayoutParams(iconSize, iconSize));
        return new Marker(position, circle, icon);
    }

    void updatePositions() {
        if (markers.size() == 0) return;
        Projection projection = map.getProjection();
        int halfSize = iconSize / 2;
        for (int i = 0; i < markers.size(); i++) {
            Marker marker = markers.valueAt(i);
            Point point = projection.toScreenLocation(marker.position);
            marker.icon.setTranslationX(point.x - halfSize);
            marker.icon.setTranslationY(point.y - halfSize);
        }
    }

    void clear() {
        for (int i = markers.size() - 1; i >= 0; i--) remove(i);
    }

    private void remove(int index) {
        Marker marker = markers.valueAt(index);
        marker.circle.remove();
        icons.removeView(marker.icon);
        markers.removeAt(index);
    }

    static LatLng toLatLng(GeoPoint position) {
        return new LatLng(position.latitude, position.longitude);
    }

    private static int iconResource(EventType type) {
        switch (type) {
            case BATTLE: return R.drawable.ic_event_battle;
            case BENEFIT: return R.drawable.ic_event_benefit;
            case NEUTRAL: return R.drawable.ic_event_neutral;
            default: return R.drawable.ic_event_unknown;
        }
    }

    static int iconColor(EventType type) {
        switch (type) {
            case BATTLE: return 0xFFC62828;
            case BENEFIT: return 0xFF2E7D32;
            case NEUTRAL: return 0xFFF0C020;
            default: return 0xFF455A64;
        }
    }
}
