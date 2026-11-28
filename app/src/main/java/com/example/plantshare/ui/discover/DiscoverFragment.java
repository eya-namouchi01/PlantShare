package com.example.plantshare.ui.discover;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.os.BundleCompat;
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
import com.example.plantshare.model.PhotoFilter;
import com.example.plantshare.ui.detail.PhotoDetailActivity;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Discover tab: random feed of public photos, or the results of a filter,
 * shown as a grid or a list. Visible to everyone, anonymous visitors included.
 */
public class DiscoverFragment extends Fragment {

    private static final String TAG = "DiscoverFragment";
    private static final int FEED_SIZE = 30;
    private static final int GRID_COLUMNS = 2;
    private static final String PREFS = "discover_prefs";
    private static final String PREF_DISPLAY_MODE = "display_mode";
    private static final String STATE_FILTER = "current_filter";

    private final AuthRepository authRepository = new AuthRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();
    private final InteractionRepository interactionRepository = new InteractionRepository();
    private final PhotoAdapter adapter = new PhotoAdapter();

    private RecyclerView recyclerView;
    private SwipeRefreshLayout swipeRefresh;
    private TextView emptyText;
    private MaterialButton displayModeButton;
    private MaterialButton filterButton;
    private View activeFilterBar;
    private TextView activeFilterText;

    /** Null: random feed. Otherwise: filtered results. */
    @Nullable private PhotoFilter currentFilter;

    /** True once photos have been loaded, so that later resumes only refresh them. */
    private boolean photosLoaded;

    /** Photos reported by the current user as abuse: never shown to them again. */
    private Set<String> myReportedIds = new HashSet<>();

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
        filterButton = view.findViewById(R.id.filter_button);
        activeFilterBar = view.findViewById(R.id.active_filter_bar);
        activeFilterText = view.findViewById(R.id.active_filter_text);

        if (savedInstanceState != null) {
            currentFilter = BundleCompat.getSerializable(savedInstanceState, STATE_FILTER, PhotoFilter.class);
        }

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

        filterButton.setOnClickListener(v ->
                FilterBottomSheet.newInstance(currentFilter)
                        .show(getChildFragmentManager(), FilterBottomSheet.TAG));
        view.findViewById(R.id.clear_filter_button).setOnClickListener(v -> setFilter(null));

        getChildFragmentManager().setFragmentResultListener(FilterBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(), (requestKey, result) -> setFilter(
                        BundleCompat.getSerializable(result, FilterBottomSheet.RESULT_FILTER, PhotoFilter.class)));

        swipeRefresh.setColorSchemeResources(R.color.leaf_600);
        swipeRefresh.setOnRefreshListener(this::loadPhotos);

        updateFilterUi();
        loadPhotos();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putSerializable(STATE_FILTER, currentFilter);
    }

    @Override
    public void onResume() {
        super.onResume();
        // The user may have logged in or out, liked or commented on the detail screen.
        adapter.setCurrentUserId(authRepository.getUid());
        if (photosLoaded) {
            if (currentFilter == null) {
                refreshDisplayedPhotos();
            } else {
                loadPhotos();
            }
        }
    }

    // --------------------------------------------------------------- filter

    private void setFilter(@Nullable PhotoFilter filter) {
        currentFilter = filter;
        updateFilterUi();
        loadPhotos();
    }

    private void updateFilterUi() {
        boolean active = currentFilter != null && !currentFilter.isEmpty();
        activeFilterBar.setVisibility(active ? View.VISIBLE : View.GONE);
        if (active) {
            int count = currentFilter.countActive();
            activeFilterText.setText(getResources().getQuantityString(R.plurals.filter_active_count, count, count));
        }
        filterButton.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                active ? R.color.leaf_600 : R.color.neutral_600)));
    }

    // ---------------------------------------------------------------- loading

    /** Random feed without filter, filtered search otherwise. */
    private void loadPhotos() {
        swipeRefresh.setRefreshing(true);
        loadMyReportedIds(() -> {
            Callback<List<Photo>> callback = new Callback<List<Photo>>() {
                @Override
                public void onSuccess(List<Photo> photos) {
                    if (!isAdded()) return;
                    swipeRefresh.setRefreshing(false);
                    photosLoaded = true;
                    showPhotos(withoutMyReports(photos));
                }

                @Override
                public void onError(Exception e) {
                    if (!isAdded()) return;
                    Log.e(TAG, "Photo loading failed", e);
                    swipeRefresh.setRefreshing(false);
                    emptyText.setText(R.string.discover_error);
                    emptyText.setVisibility(View.VISIBLE);
                }
            };
            if (currentFilter == null) {
                photoRepository.getRandomFeed(FEED_SIZE, callback);
            } else {
                photoRepository.search(currentFilter, callback);
            }
        });
    }

    /** Reloads the photos already shown, keeping their order (updates likes and comments). */
    private void refreshDisplayedPhotos() {
        loadMyReportedIds(() -> photoRepository.getPhotosByIds(adapter.getPhotoIds(),
                new Callback<List<Photo>>() {
                    @Override
                    public void onSuccess(List<Photo> photos) {
                        if (isAdded()) showPhotos(withoutMyReports(photos));
                    }

                    @Override
                    public void onError(Exception e) {
                        Log.w(TAG, "Counter refresh failed", e);
                    }
                }));
    }

    private void showPhotos(List<Photo> photos) {
        adapter.setPhotos(photos);
        emptyText.setText(currentFilter == null ? R.string.discover_empty : R.string.filter_no_result);
        emptyText.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Loads the ids of the photos reported as abuse by the current user, then runs the next action. */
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
                // Not blocking: the photos are shown without this filter.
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

    // ----------------------------------------------------------- display mode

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
