package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapViewportTest {
    @Test
    void convertsMapCellToItsVisualCenterAndBack() {
        MapViewport viewport = new MapViewport(WorldMap.createDefault());
        MapPosition position = new MapPosition(10, 15);

        MapPoint pixel = viewport.mapToView(position);

        assertEquals(84, pixel.x());
        assertEquals(124, pixel.y());
        assertEquals(position, viewport.viewToMap(pixel.x(), pixel.y()).orElseThrow());
    }

    @Test
    void mapsTopLeftAndBottomRightCellsAndRejectsOutsidePixels() {
        MapViewport viewport = new MapViewport(WorldMap.createDefault());

        assertEquals(new MapPosition(0, 0), viewport.viewToMap(0, 0).orElseThrow());
        assertEquals(new MapPosition(63, 63), viewport.viewToMap(511.99, 511.99).orElseThrow());
        assertTrue(viewport.viewToMap(-0.01, 0).isEmpty());
        assertTrue(viewport.viewToMap(0, -0.01).isEmpty());
        assertTrue(viewport.viewToMap(512, 10).isEmpty());
        assertTrue(viewport.viewToMap(10, 512).isEmpty());
        assertTrue(viewport.viewToMap(Double.NaN, 10).isEmpty());
    }

    @Test
    void repeatedRenderingProjectionDoesNotChangeLogicalPositionOrViewport() {
        MapViewport viewport = new MapViewport(WorldMap.createDefault());
        MapPosition position = new MapPosition(1, 1);
        MapPoint firstProjection = viewport.mapToView(position);

        for (int iteration = 0; iteration < 100; iteration++) {
            assertEquals(firstProjection, viewport.mapToView(position));
        }

        assertEquals(new MapPosition(1, 1), position);
        assertEquals(512, viewport.widthPixels());
        assertEquals(512, viewport.heightPixels());
    }

    @Test
    void rejectsProjectionOfLogicalPositionOutsideWorldMap() {
        MapViewport viewport = new MapViewport(WorldMap.createDefault());

        assertFalse(viewport.viewToMap(511.99, 511.99).isEmpty());
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> viewport.mapToView(new MapPosition(64, 10)));
    }
}
