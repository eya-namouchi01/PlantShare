package com.example.plantshare.util;

import android.content.Context;
import android.graphics.Color;

import androidx.core.content.ContextCompat;

import com.example.plantshare.R;
import com.example.plantshare.model.Photo;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.CopyrightOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.XYTileSource;

/** Shared map setup: OpenStreetMap tiles, photo markers, approximate-location areas. */
public final class MapUtils {

    public static final GeoPoint TRIOLET = new GeoPoint(43.6331, 3.8620);
    public static final GeoPoint JARDIN_PLANTES = new GeoPoint(43.6145, 3.8730);
    public static final double CAMPUS_ZOOM = 17.0;
    /** OpenStreetMap France tiles: free community server, no API key. */
    private static final OnlineTileSourceBase OSM_FRANCE = new XYTileSource(
            "OsmFrance", 0, 20, 256, ".png",
            new String[]{
                    "https://a.tile.openstreetmap.fr/osmfr/",
                    "https://b.tile.openstreetmap.fr/osmfr/",
                    "https://c.tile.openstreetmap.fr/osmfr/"},
            "© OpenStreetMap France | © OpenStreetMap contributors");

    /** Radius of the area drawn around a photo published with an approximate location. */
    private static final double APPROXIMATE_RADIUS_METERS = 100;

    private MapUtils() {
    }

    /** OpenStreetMap tiles, pinch-to-zoom, no +/- buttons, mandatory copyright notice. */
    public static void setup(MapView map) {
        map.setTileSource(OSM_FRANCE);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setTilesScaledToDpi(true);
        map.getOverlays().add(new CopyrightOverlay(map.getContext()));
    }

    public static GeoPoint positionOf(Photo photo) {
        return new GeoPoint(photo.latitude, photo.longitude);
    }

    /** Adds a pin at the photo position and returns it. */
    public static Marker addPhotoMarker(MapView map, Photo photo) {
        Context context = map.getContext();
        Marker marker = new Marker(map);
        marker.setPosition(positionOf(photo));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setIcon(ContextCompat.getDrawable(context, R.drawable.ic_map_marker));
        marker.setTitle(photo.placeName);
        marker.setInfoWindow(null);
        map.getOverlays().add(marker);
        return marker;
    }

    /** For an approximate location, draws a light circle showing where the plant may be. */
    public static void addApproximateArea(MapView map, Photo photo) {
        if (photo.preciseLocation) return;
        int green = ContextCompat.getColor(map.getContext(), R.color.leaf_600);

        Polygon area = new Polygon(map);
        area.setPoints(Polygon.pointsAsCircle(positionOf(photo), APPROXIMATE_RADIUS_METERS));
        area.getFillPaint().setColor(Color.argb(40, Color.red(green), Color.green(green), Color.blue(green)));
        area.getOutlinePaint().setColor(green);
        area.getOutlinePaint().setStrokeWidth(2f);
        area.setInfoWindow(null);
        // Taps go through the area to the marker underneath.
        area.setOnClickListener((polygon, mapView, eventPos) -> false);
        map.getOverlays().add(area);
    }
}
