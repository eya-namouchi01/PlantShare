package com.example.plantshare.ui.map;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.InteractionRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.detail.PhotoDetailActivity;
import com.example.plantshare.util.MapUtils;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Map tab: one pin per photo (OpenStreetMap). A light circle marks photos
 * published with an approximate location. Tapping a pin opens the photo.
 */
public class MapFragment extends Fragment {

    private static final String TAG = "MapFragment";
    private static final double MY_POSITION_ZOOM = 18.0;

    private final PhotoRepository photoRepository = new PhotoRepository();
    private final InteractionRepository interactionRepository = new InteractionRepository();

    private MapView mapView;
    private ProgressBar progress;

    /** Overlays added for photos, removed before each reload. */
    private final List<Overlay> photoOverlays = new ArrayList<>();
    @Nullable private Marker myPositionMarker;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasLocationPermission()) {
                    centerOnMyPosition();
                } else {
                    Toast.makeText(requireContext(), R.string.publish_location_denied, Toast.LENGTH_LONG).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mapView = view.findViewById(R.id.map_view);
        progress = view.findViewById(R.id.progress);

        MapUtils.setup(mapView);
        mapView.getController().setZoom(MapUtils.CAMPUS_ZOOM);
        mapView.getController().setCenter(MapUtils.TRIOLET);

        view.findViewById(R.id.go_triolet_button).setOnClickListener(v ->
                mapView.getController().animateTo(MapUtils.TRIOLET, MapUtils.CAMPUS_ZOOM, null));
        view.findViewById(R.id.go_jardin_button).setOnClickListener(v ->
                mapView.getController().animateTo(MapUtils.JARDIN_PLANTES, MapUtils.CAMPUS_ZOOM, null));
        view.findViewById(R.id.my_position_button).setOnClickListener(v -> {
            if (hasLocationPermission()) {
                centerOnMyPosition();
            } else {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION});
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        mapView.onResume();
        loadPhotos(); // new photos may have been published meanwhile
    }

    @Override
    public void onPause() {
        super.onPause();
        mapView.onPause();
    }

    // ---------------------------------------------------------------- photos

    private void loadPhotos() {
        progress.setVisibility(View.VISIBLE);
        interactionRepository.getMyReportedPhotoIds(new Callback<Set<String>>() {
            @Override
            public void onSuccess(Set<String> reportedIds) {
                if (isAdded()) loadMapPhotos(reportedIds);
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Reported ids loading failed", e);
                if (isAdded()) loadMapPhotos(new HashSet<>());
            }
        });
    }

    private void loadMapPhotos(Set<String> hiddenIds) {
        photoRepository.getMapPhotos(new Callback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) return;
                progress.setVisibility(View.GONE);
                showPhotos(photos, hiddenIds);
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                Log.e(TAG, "Map photos loading failed", e);
                progress.setVisibility(View.GONE);
                Toast.makeText(requireContext(), R.string.discover_error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showPhotos(List<Photo> photos, Set<String> hiddenIds) {
        mapView.getOverlays().removeAll(photoOverlays);
        photoOverlays.clear();

        int before = mapView.getOverlays().size();
        // Areas first, so that markers are drawn above them and receive the taps.
        for (Photo photo : photos) {
            if (!hiddenIds.contains(photo.id)) MapUtils.addApproximateArea(mapView, photo);
        }
        for (Photo photo : photos) {
            if (hiddenIds.contains(photo.id)) continue;
            Marker marker = MapUtils.addPhotoMarker(mapView, photo);
            marker.setOnMarkerClickListener((clicked, map) -> {
                PhotoDetailActivity.start(requireContext(), photo.id);
                return true;
            });
        }
        photoOverlays.addAll(mapView.getOverlays().subList(before, mapView.getOverlays().size()));
        mapView.invalidate();
    }

    // ------------------------------------------------------------ my position

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission") // checked by the caller
    private void centerOnMyPosition() {
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, new CancellationTokenSource().getToken())
                .addOnSuccessListener(location -> {
                    if (!isAdded()) return;
                    if (location == null) {
                        Toast.makeText(requireContext(), R.string.publish_location_unavailable, Toast.LENGTH_LONG).show();
                        return;
                    }
                    GeoPoint position = new GeoPoint(location.getLatitude(), location.getLongitude());
                    showMyPosition(position);
                    mapView.getController().animateTo(position, MY_POSITION_ZOOM, null);
                });
    }

    private void showMyPosition(GeoPoint position) {
        if (myPositionMarker == null) {
            myPositionMarker = new Marker(mapView);
            myPositionMarker.setIcon(ContextCompat.getDrawable(requireContext(), R.drawable.ic_my_position));
            myPositionMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            myPositionMarker.setInfoWindow(null);
            myPositionMarker.setOnMarkerClickListener((marker, map) -> true);
            mapView.getOverlays().add(myPositionMarker);
        }
        myPositionMarker.setPosition(position);
        mapView.invalidate();
    }
}
