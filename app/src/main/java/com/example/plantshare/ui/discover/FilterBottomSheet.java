package com.example.plantshare.ui.discover;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.os.BundleCompat;
import androidx.core.util.Pair;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.FilterOptions;
import com.example.plantshare.model.PhotoFilter;
import com.example.plantshare.util.DateUtils;
import com.example.plantshare.util.LocationUtils;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Bottom sheet to filter photos by site, place, period, author and distance.
 * The chosen PhotoFilter is returned with the Fragment Result API;
 * a result without filter means "back to the random feed".
 */
public class FilterBottomSheet extends BottomSheetDialogFragment {

    public static final String TAG = "FilterBottomSheet";
    public static final String REQUEST_KEY = "photo_filter_request";
    public static final String RESULT_FILTER = "photo_filter";
    private static final String ARG_FILTER = "current_filter";
    private static final int DEFAULT_RADIUS_METERS = 200;

    private final PhotoRepository photoRepository = new PhotoRepository();
    private final AuthRepository authRepository = new AuthRepository();

    private ChipGroup siteChips;
    private MaterialAutoCompleteTextView placeInput;
    private MaterialAutoCompleteTextView authorInput;
    private MaterialButton periodButton;
    private MaterialButton clearPeriodButton;
    private MaterialSwitch radiusSwitch;
    private Slider radiusSlider;
    private TextView radiusValueText;
    private TextView radiusLocationText;

    // Selected values
    @Nullable private Date startDate;
    @Nullable private Date endDate;
    @Nullable private String selectedAuthorId;
    @Nullable private Double latitude;
    @Nullable private Double longitude;

    /** Author dropdown: index 0 = "all authors", then one uid per label. */
    private final List<String> authorIds = new ArrayList<>();
    private final List<String> authorLabels = new ArrayList<>();

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasLocationPermission()) {
                    fetchLocation();
                } else {
                    radiusSwitch.setChecked(false);
                    radiusLocationText.setText(R.string.publish_location_denied);
                }
            });

    public static FilterBottomSheet newInstance(@Nullable PhotoFilter currentFilter) {
        FilterBottomSheet sheet = new FilterBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_FILTER, currentFilter);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_filter_sheet, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        siteChips = view.findViewById(R.id.site_chips);
        placeInput = view.findViewById(R.id.place_input);
        authorInput = view.findViewById(R.id.author_input);
        periodButton = view.findViewById(R.id.period_button);
        clearPeriodButton = view.findViewById(R.id.clear_period_button);
        radiusSwitch = view.findViewById(R.id.radius_switch);
        radiusSlider = view.findViewById(R.id.radius_slider);
        radiusValueText = view.findViewById(R.id.radius_value);
        radiusLocationText = view.findViewById(R.id.radius_location);

        periodButton.setOnClickListener(v -> showPeriodPicker());
        clearPeriodButton.setOnClickListener(v -> {
            startDate = null;
            endDate = null;
            updatePeriodButton();
        });
        authorInput.setOnItemClickListener((parent, itemView, position, id) ->
                selectedAuthorId = authorIds.get(position));
        radiusSwitch.setOnCheckedChangeListener((button, checked) -> onRadiusToggled(checked));
        radiusSlider.addOnChangeListener((slider, value, fromUser) -> updateRadiusValue());
        view.findViewById(R.id.apply_button).setOnClickListener(v -> apply());
        view.findViewById(R.id.reset_button).setOnClickListener(v -> sendResult(null));

        radiusSlider.setValue(DEFAULT_RADIUS_METERS);
        prefill(BundleCompat.getSerializable(requireArguments(), ARG_FILTER, PhotoFilter.class));
        updatePeriodButton();
        updateRadiusValue();
        loadOptions();
    }

    /** Shows the criteria currently applied. */
    private void prefill(@Nullable PhotoFilter filter) {
        if (filter == null) {
            siteChips.check(R.id.chip_site_all);
            return;
        }
        if (FirestoreContract.SITE_TRIOLET.equals(filter.site)) {
            siteChips.check(R.id.chip_site_triolet);
        } else if (FirestoreContract.SITE_JARDIN_PLANTES.equals(filter.site)) {
            siteChips.check(R.id.chip_site_jardin);
        } else {
            siteChips.check(R.id.chip_site_all);
        }
        if (filter.placeName != null) placeInput.setText(filter.placeName, false);
        startDate = filter.startDate;
        endDate = filter.endDate;
        selectedAuthorId = filter.authorId;
        if (filter.hasRadius()) {
            latitude = filter.centerLatitude;
            longitude = filter.centerLongitude;
            radiusSlider.setValue(filter.radiusMeters);
            radiusSwitch.setChecked(true);
        }
    }

    // --------------------------------------------------------------- options

    private void loadOptions() {
        photoRepository.getFilterOptions(new Callback<FilterOptions>() {
            @Override
            public void onSuccess(FilterOptions options) {
                if (!isAdded()) return;
                placeInput.setSimpleItems(options.placeNames.toArray(new String[0]));
                fillAuthors(options.authors);
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Filter options loading failed", e);
            }
        });
    }

    private void fillAuthors(Map<String, String> authors) {
        authorIds.clear();
        authorLabels.clear();
        authorIds.add(null);
        authorLabels.add(getString(R.string.filter_all_authors));

        String currentUid = authRepository.getUid();
        for (Map.Entry<String, String> author : authors.entrySet()) {
            authorIds.add(author.getKey());
            authorLabels.add(author.getKey().equals(currentUid)
                    ? getString(R.string.filter_author_you)
                    : author.getValue());
        }
        authorInput.setSimpleItems(authorLabels.toArray(new String[0]));

        int selectedIndex = Math.max(0, authorIds.indexOf(selectedAuthorId));
        authorInput.setText(authorLabels.get(selectedIndex), false);
    }

    // ---------------------------------------------------------------- period

    private void showPeriodPicker() {
        MaterialDatePicker.Builder<Pair<Long, Long>> builder = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.filter_period_title);
        if (startDate != null && endDate != null) {
            builder.setSelection(new Pair<>(DateUtils.toUtcSelection(startDate), DateUtils.toUtcSelection(endDate)));
        }
        MaterialDatePicker<Pair<Long, Long>> picker = builder.build();
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection.first != null) startDate = DateUtils.startOfDayFromUtcSelection(selection.first);
            if (selection.second != null) endDate = DateUtils.endOfDayFromUtcSelection(selection.second);
            updatePeriodButton();
        });
        picker.show(getChildFragmentManager(), "period_picker");
    }

    private void updatePeriodButton() {
        if (startDate == null && endDate == null) {
            periodButton.setText(R.string.filter_period_any);
            clearPeriodButton.setVisibility(View.GONE);
        } else {
            periodButton.setText(getString(R.string.filter_period_value,
                    startDate != null ? DateUtils.formatDate(startDate) : "…",
                    endDate != null ? DateUtils.formatDate(endDate) : "…"));
            clearPeriodButton.setVisibility(View.VISIBLE);
        }
    }

    // ---------------------------------------------------------------- radius

    private void onRadiusToggled(boolean enabled) {
        radiusSlider.setEnabled(enabled);
        if (!enabled) {
            radiusLocationText.setText(R.string.filter_radius_off);
            return;
        }
        if (latitude != null && longitude != null) {
            radiusLocationText.setText(LocationUtils.format(latitude, longitude));
        } else if (hasLocationPermission()) {
            fetchLocation();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission") // checked by the caller
    private void fetchLocation() {
        radiusLocationText.setText(R.string.publish_location_searching);
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, new CancellationTokenSource().getToken())
                .addOnSuccessListener(location -> {
                    if (!isAdded()) return;
                    if (location == null) {
                        radiusLocationText.setText(R.string.publish_location_unavailable);
                        return;
                    }
                    latitude = location.getLatitude();
                    longitude = location.getLongitude();
                    radiusLocationText.setText(LocationUtils.format(latitude, longitude));
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) radiusLocationText.setText(R.string.publish_location_unavailable);
                });
    }

    private void updateRadiusValue() {
        radiusValueText.setText(getString(R.string.filter_radius_value, (int) radiusSlider.getValue()));
    }

    // ---------------------------------------------------------------- result

    private void apply() {
        PhotoFilter filter = new PhotoFilter();

        int siteChip = siteChips.getCheckedChipId();
        if (siteChip == R.id.chip_site_triolet) {
            filter.site = FirestoreContract.SITE_TRIOLET;
        } else if (siteChip == R.id.chip_site_jardin) {
            filter.site = FirestoreContract.SITE_JARDIN_PLANTES;
        }

        String place = placeInput.getText() == null ? "" : placeInput.getText().toString().trim();
        filter.placeName = TextUtils.isEmpty(place) ? null : place;
        filter.startDate = startDate;
        filter.endDate = endDate;
        filter.authorId = selectedAuthorId;

        if (radiusSwitch.isChecked()) {
            if (latitude == null || longitude == null) {
                Toast.makeText(requireContext(), R.string.filter_radius_no_location, Toast.LENGTH_LONG).show();
                return;
            }
            filter.centerLatitude = latitude;
            filter.centerLongitude = longitude;
            filter.radiusMeters = (int) radiusSlider.getValue();
        }

        sendResult(filter.isEmpty() ? null : filter);
    }

    private void sendResult(@Nullable PhotoFilter filter) {
        Bundle result = new Bundle();
        result.putSerializable(RESULT_FILTER, filter);
        getParentFragmentManager().setFragmentResult(REQUEST_KEY, result);
        dismiss();
    }
}
