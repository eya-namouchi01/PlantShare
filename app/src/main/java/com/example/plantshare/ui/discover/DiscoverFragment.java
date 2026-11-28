package com.example.plantshare.ui.discover;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.InteractionRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.detail.PhotoDetailActivity;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Discover tab: random feed of public photos, shown as a grid or a list.
 * Visible to everyone, including anonymous visitors.
 */
public class DiscoverFragment extends Fragment {

    private static final String TAG = "DiscoverFragment";
    private static final int FEED_SIZE = 30;
    private static final int GRID_COLUMNS = 2;
    private static final String PREFS = "discover_prefs";
    private static final String PREF_DISPLAY_MODE = "display_mode";

    private final AuthRepository authRepository = new AuthRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();
    private final InteractionRepository interactionRepository = new InteractionRepository();
    private final PhotoAdapter adapter = new PhotoAdapter();

    /** Photos reported by the current user: never shown to them again. */
    private Set<String> myReportedIds = new HashSet<>();

    /** True once the feed has been loaded, so that later resumes only refresh counters. */
    private boolean feedLoaded;

    private RecyclerView recyclerView;
    private SwipeRefreshLayout swipeRefresh;
    private TextView emptyText;
    private MaterialButton displayModeButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_discover, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        recyclerView = view.findViewById(R.id.photo_list);
        swipeRefresh = view.findViewById(R.id.swipe_refresh);
        emptyText = view.findViewById(R.id.empty_text);
        displayModeButton = view.findViewById(R.id.display_mode_button);

        recyclerView.setAdapter(adapter);
        adapter.setOnPhotoClickListener(photo ->
                PhotoDetailActivity.start(requireContext(), photo.id));
        applyDisplayMode(loadDisplayMode());

        displayModeButton.setOnClickListener(v -> {
            int next = adapter.getDisplayMode() == PhotoAdapter.MODE_GRID
                    ? PhotoAdapter.MODE_LIST
                    : PhotoAdapter.MODE_GRID;
            applyDisplayMode(next);
            saveDisplayMode(next);
        });

        swipeRefresh.setColorSchemeResources(R.color.leaf_600);
        swipeRefresh.setOnRefreshListener(this::loadFeed);

        loadFeed();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The user may have logged in or out, liked or commented on the detail screen.
        adapter.setCurrentUserId(authRepository.getUid());
        if (feedLoaded) refreshDisplayedPhotos();
    }

    private void loadFeed() {
        swipeRefresh.setRefreshing(true);
        loadMyReportedIds(this::loadRandomPhotos);
    }

    private void loadRandomPhotos() {
        photoRepository.getRandomFeed(FEED_SIZE, new Callback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) return;
                swipeRefresh.setRefreshing(false);
                feedLoaded = true;
                photos = withoutMyReports(photos);
                adapter.setPhotos(photos);
                emptyText.setText(R.string.discover_empty);
                emptyText.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                Log.e(TAG, "Feed loading failed", e);
                swipeRefresh.setRefreshing(false);
                emptyText.setText(R.string.discover_error);
                emptyText.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Reloads the photos already shown, keeping their order (updates likes and comments). */
    private void refreshDisplayedPhotos() {
        loadMyReportedIds(this::reloadDisplayedPhotos);
    }

    private void reloadDisplayedPhotos() {
        photoRepository.getPhotosByIds(adapter.getPhotoIds(), new Callback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) return;
                photos = withoutMyReports(photos);
                adapter.setPhotos(photos);
                emptyText.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Counter refresh failed", e);
            }
        });
    }

    /** Loads the ids of the photos reported by the current user, then runs the next action. */
    private void loadMyReportedIds(Runnable next) {
        interactionRepository.getMyReportedPhotoIds(new Callback<Set<String>>() {
            @Override
            public void onSuccess(Set<String> ids) {
                if (!isAdded()) return;
                myReportedIds = ids;
                next.run();
            }

            @Override
            public void onError(Exception e) {
                // Not blocking: the feed is shown without this filter.
                Log.w(TAG, "Reported ids loading failed", e);
                if (isAdded()) next.run();
            }
        });
    }

    private List<Photo> withoutMyReports(List<Photo> photos) {
        List<Photo> visible = new ArrayList<>();
        for (Photo photo : photos) {
            if (!myReportedIds.contains(photo.id)) visible.add(photo);
        }
        return visible;
    }

    private void applyDisplayMode(int mode) {
        adapter.setDisplayMode(mode);
        if (mode == PhotoAdapter.MODE_LIST) {
            recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
            displayModeButton.setIconResource(R.drawable.ic_layout_grid);
            displayModeButton.setContentDescription(getString(R.string.discover_show_grid));
        } else {
            recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), GRID_COLUMNS));
            displayModeButton.setIconResource(R.drawable.ic_list);
            displayModeButton.setContentDescription(getString(R.string.discover_show_list));
        }
    }

    private int loadDisplayMode() {
        return prefs().getInt(PREF_DISPLAY_MODE, PhotoAdapter.MODE_GRID);
    }

    private void saveDisplayMode(int mode) {
        prefs().edit().putInt(PREF_DISPLAY_MODE, mode).apply();
    }

    private SharedPreferences prefs() {
        return requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
