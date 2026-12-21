/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.tadris.fitness.ui.record;

import android.annotation.SuppressLint;
import android.location.Location;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.model.Rotation;
import org.mapsforge.map.android.view.MapView;
import org.mapsforge.map.view.InputListener;

import java.util.ArrayDeque;
import java.util.Iterator;

import de.tadris.fitness.recording.component.GpsComponent;
import de.tadris.fitness.recording.event.LocationChangeEvent;
import de.tadris.fitness.util.LocationUtils;

public class NavigationModeHandler implements View.OnTouchListener, View.OnClickListener, InputListener {
    // 车头朝上：最近 10 秒内最近的一个至少 7 米远的点，用来确定行进方向
    private static final long HEADING_WINDOW_MS = 10_000L;
    private static final double HEADING_MIN_DISTANCE_METERS = 7.0;
    // 角度平滑系数与最小重绘角度
    private static final float HEADING_SMOOTHING = 0.35f;
    private static final float HEADING_MIN_CHANGE_DEGREES = 1.5f;
    private static final float MAX_HEADING_ACCURACY_METERS = 25f;

    private boolean focusedInitially = false;
    private NavigationMode navigationMode = NavigationMode.Automatic;
    private boolean navigationModeUpdateReq = true;
    @Nullable
    private NavigationModeListener navigationModeListener = null;
    private LatLong currentGpsPosition = null;
    private final MapView mapView;

    private boolean headingUpEnabled = false;
    private float currentMapRotationDegrees = 0f;
    private final ArrayDeque<TrackPoint> recentPositions = new ArrayDeque<>();

    private static class TrackPoint {
        final long time;
        final double latitude;
        final double longitude;

        TrackPoint(long time, double latitude, double longitude) {
            this.time = time;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public enum NavigationMode {
        Automatic,
        Manual,
        ManualInScope
    }

    public interface NavigationModeListener {

        void onNavigationModeChanged(final NavigationMode mode);

    };

    NavigationModeHandler(final MapView mapView) {
        this.mapView = mapView;
    }

    void init() {
        EventBus.getDefault().register(this);
        mapView.addInputListener(this);
    }

    void deinit() {
        EventBus.getDefault().unregister(this);
    }

    public void setNavigationModeListener(final NavigationModeListener listener) {
        removeNavigationModeListener();
        navigationModeListener = listener;
    }

    public void removeNavigationModeListener() {
        navigationModeListener = null;
    }

    public void setHeadingUpEnabled(boolean enabled) {
        if (this.headingUpEnabled == enabled) {
            return;
        }
        this.headingUpEnabled = enabled;
        this.recentPositions.clear();
        if (enabled) {
            Rotation rotation = mapView.getMapRotation();
            this.currentMapRotationDegrees = rotation == null
                    ? 0f : normalizeDegrees(rotation.degrees);
        } else {
            // 关闭时马上恢复默认的正北朝上
            this.currentMapRotationDegrees = 0f;
            applyMapRotation(0f);
        }
    }

    public boolean isHeadingUpEnabled() {
        return headingUpEnabled;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View v, MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN: {
                updateMode(NavigationMode.ManualInScope, UpdateMode.OnChange);
            }
            break;
            case MotionEvent.ACTION_UP: {
                if(distanceThresholdExceeds()){
                    updateMode(NavigationMode.Manual, UpdateMode.OnChange);
                } else {
                    updateMode(NavigationMode.Automatic, UpdateMode.OnChange);
                }
            }
            break;
            case MotionEvent.ACTION_MOVE: {
                if (distanceThresholdExceeds()) {
                    updateMode(NavigationMode.Manual, UpdateMode.OnChange);
                }
            }
            break;
        }

        managePositioning();
        return false;
    }

    private enum UpdateMode {
        ForceUpdate,
        OnChange
    }

    private void updateMode(final NavigationMode mode, final UpdateMode strategy) {
        switch (strategy) {
            case ForceUpdate: {
                navigationModeUpdateReq = true;
            }
            break;
            case OnChange: {
                navigationModeUpdateReq = navigationMode != NavigationMode.Manual
                        && navigationMode != mode;
            }
        }

        if (navigationModeUpdateReq) {
            navigationMode = mode;
        }
    }

    @Override
    public void onMoveEvent() {
    }

    @Override
    public void onZoomEvent() {
    }

    @Override
    public void onClick(View v) {
        updateMode(NavigationMode.Automatic, UpdateMode.ForceUpdate);
        managePositioning();
    }

    @Subscribe
    public void onLocationChange(LocationChangeEvent e) {
        currentGpsPosition = GpsComponent.locationToLatLong(e.location);

        if (headingUpEnabled && e.location != null) {
            updateHeadingUp(e.location);
        }

        if (navigationMode == NavigationMode.ManualInScope && distanceThresholdExceeds()) {
            updateMode(NavigationMode.Manual, UpdateMode.OnChange);
        }

        managePositioning();
    }

    private void updateHeadingUp(Location location) {
        if (!location.hasAccuracy() || location.getAccuracy() <= 0f
                || location.getAccuracy() > MAX_HEADING_ACCURACY_METERS) {
            return;
        }

        long now = LocationUtils.getTimeFor(location);
        while (!recentPositions.isEmpty() && now - recentPositions.peekFirst().time > HEADING_WINDOW_MS) {
            recentPositions.removeFirst();
        }

        TrackPoint reference = null;
        float[] results = new float[2];
        Iterator<TrackPoint> iterator = recentPositions.descendingIterator();
        while (iterator.hasNext()) {
            TrackPoint point = iterator.next();
            Location.distanceBetween(
                    point.latitude, point.longitude, location.getLatitude(), location.getLongitude(), results);
            if (results[0] >= HEADING_MIN_DISTANCE_METERS) {
                reference = point;
                break;
            }
        }

        if (reference != null) {
            float delta = normalizeDegrees(-results[1] - currentMapRotationDegrees);
            if (Math.abs(delta) >= HEADING_MIN_CHANGE_DEGREES) {
                currentMapRotationDegrees = normalizeDegrees(
                        currentMapRotationDegrees + delta * HEADING_SMOOTHING);
                applyMapRotation(currentMapRotationDegrees);
            }
        }

        recentPositions.addLast(new TrackPoint(now, location.getLatitude(), location.getLongitude()));
    }

    private void applyMapRotation(float degrees) {
        float centerX = mapView.getWidth() / 2f;
        float centerY = mapView.getHeight() / 2f;
        mapView.getModel().mapViewPosition.setRotation(new Rotation(degrees, centerX, centerY));
    }

    private static float normalizeDegrees(float degrees) {
        float normalized = degrees % 360f;
        if (normalized > 180f) {
            normalized -= 360f;
        } else if (normalized <= -180f) {
            normalized += 360f;
        }
        return normalized;
    }


    private boolean shouldFocus() {
        return currentGpsPosition != null
                && (!focusedInitially || navigationMode == NavigationMode.Automatic);
    }

    private boolean distanceThresholdExceeds() {
        if (currentGpsPosition == null) {
            return false;
        }

        final LatLong center = mapView.getBoundingBox().getCenterPoint();
        final double distanceMeter = Math.abs(currentGpsPosition.sphericalDistance(center));

        return distanceMeter > 50;
    }

    private void managePositioning() {
        if (currentGpsPosition != null) {
            announcePositionUpdate();
            announceNavigationMode();
        }
    }

    private void announcePositionUpdate() {
        if (shouldFocus()) {
            mapView.getModel().mapViewPosition.animateTo(currentGpsPosition);

            if (!focusedInitially) {
                focusedInitially = true;
            }
        }
    }

    private void announceNavigationMode() {
        if (navigationMode != null && navigationModeUpdateReq) {
            if (navigationModeListener != null) {
                navigationModeListener.onNavigationModeChanged(navigationMode);
            }
            navigationModeUpdateReq = false;
        }
    }
}
