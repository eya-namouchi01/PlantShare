package com.example.plantshare.ui.publish;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.MediaRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.data.SpeciesRepository;
import com.example.plantshare.model.Photo;
import com.example.plantshare.model.SpeciesSuggestion;
import com.example.plantshare.ui.auth.LoginActivity;
import com.example.plantshare.ui.detail.PhotoDetailActivity;
import com.example.plantshare.util.DateUtils;
import com.example.plantshare.util.ImageUtils;
import com.example.plantshare.util.LocationUtils;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.Timestamp;

import java.io.File;
import java.nio.file.Files;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import com.example.plantshare.model.FilterOptions;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
/**
 * Publication form: photo (camera or gallery), location, site, place name,
 * shooting date and texts. The image is stored in "media", then the photo
 * document is created with the media id and a thumbnail.
 */
public class PublishActivity extends AppCompatActivity {

    private static final String TAG = "PublishActivity";
    private static final String STATE_CAMERA_URI = "camera_uri";
    private static final String STATE_IMAGE_URI = "image_uri";

    private final AuthRepository authRepository = new AuthRepository();
    private final MediaRepository mediaRepository = new MediaRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    // Views
    private ImageView previewImage;
    private TextView previewEmpty;
    private TextView locationText;
    private MaterialSwitch preciseSwitch;
    private RadioGroup siteGroup;
    private TextInputLayout placeLayout;
    private MaterialAutoCompleteTextView placeInput;
    private TextInputEditText descriptionInput;
    private TextInputEditText howToGetThereInput;
    private MaterialButton dateButton;
    private MaterialButton publishButton;
    private ProgressBar progress;

    // Form state
    private Uri selectedImageUri;
    private Uri cameraOutputUri;
    private Double latitude;
    private Double longitude;
    private final Calendar takenAt = Calendar.getInstance();
    private final SpeciesRepository speciesRepository = new SpeciesRepository();
    private TextView speciesText;
    private MaterialButton identifyButton;
    @Nullable
    private SpeciesSuggestion selectedSpecies;
    private static final String TAG_VOICE_NOTE = "voice_note";
    @Nullable private String voiceNoteId;
    private long voiceNoteDurationSec;

    // ------------------------------------------------------------ launchers

    private final ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) onImageSelected(uri);
            });

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (Boolean.TRUE.equals(success) && cameraOutputUri != null) {
                    onImageSelected(cameraOutputUri);
                }
            });

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasLocationPermission()) {
                    fetchLocation();
                } else {
                    locationText.setText(R.string.publish_location_denied);
                }
            });

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Only registered users can publish.
        if (!authRepository.isRegistered()) {
            Toast.makeText(this, R.string.publish_login_required, Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_publish);
        bindViews();
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.voice_note_container, new VoiceNoteFragment(), TAG_VOICE_NOTE)
                    .commit();
        }

        if (savedInstanceState != null) {
            cameraOutputUri = savedInstanceState.getParcelable(STATE_CAMERA_URI);
            Uri restored = savedInstanceState.getParcelable(STATE_IMAGE_URI);
            if (restored != null) onImageSelected(restored);
        }

        updateDateButton();
        requestLocation();
        loadPlaceSuggestions();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putParcelable(STATE_CAMERA_URI, cameraOutputUri);
        outState.putParcelable(STATE_IMAGE_URI, selectedImageUri);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }

    private void bindViews() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        previewImage = findViewById(R.id.preview_image);
        previewEmpty = findViewById(R.id.preview_empty);
        locationText = findViewById(R.id.location_text);
        preciseSwitch = findViewById(R.id.precise_switch);
        siteGroup = findViewById(R.id.site_group);
        placeLayout = findViewById(R.id.place_layout);
        placeInput = findViewById(R.id.place_input);
        descriptionInput = findViewById(R.id.description_input);
        howToGetThereInput = findViewById(R.id.how_to_get_there_input);
        dateButton = findViewById(R.id.date_button);
        publishButton = findViewById(R.id.publish_button);
        progress = findViewById(R.id.progress);

        findViewById(R.id.camera_button).setOnClickListener(v -> openCamera());
        findViewById(R.id.gallery_button).setOnClickListener(v -> pickImageLauncher.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        findViewById(R.id.location_button).setOnClickListener(v -> requestLocation());
        dateButton.setOnClickListener(v -> showDatePicker());
        publishButton.setOnClickListener(v -> attemptPublish());
        speciesText = findViewById(R.id.species_text);
        identifyButton = findViewById(R.id.identify_button);
        identifyButton.setOnClickListener(v -> identifySpecies());
    }

    // ---------------------------------------------------------------- photo

    private void openCamera() {
        File directory = new File(getCacheDir(), "camera");
        if (!directory.exists() && !directory.mkdirs()) {
            Toast.makeText(this, R.string.error_generic, Toast.LENGTH_SHORT).show();
            return;
        }
        File file = new File(directory, "photo_" + System.currentTimeMillis() + ".jpg");
        cameraOutputUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
        takePictureLauncher.launch(cameraOutputUri);
    }

    private void onImageSelected(Uri uri) {
        selectedImageUri = uri;
        previewImage.setImageURI(null); // forces a refresh if the same uri is reused
        previewImage.setImageURI(uri);
        previewImage.setVisibility(View.VISIBLE);
        previewEmpty.setVisibility(View.GONE);
        setSelectedSpecies(null);
    }

    // ------------------------------------------------------------- location

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** True only if the user granted the precise (GPS) location. */
    private boolean hasFineLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }
    private void requestLocation() {
        if (hasLocationPermission()) {
            fetchLocation();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    @SuppressLint("MissingPermission") // checked in requestLocation()
    private void fetchLocation() {
        locationText.setText(R.string.publish_location_searching);

        // Precise permission -> GPS; approximate permission only -> network-based position (~3 km).
        boolean precisePermission = hasFineLocationPermission();
        int priority = precisePermission
                ? Priority.PRIORITY_HIGH_ACCURACY
                : Priority.PRIORITY_BALANCED_POWER_ACCURACY;

        // Without precise permission we cannot publish an exact position.
        if (!precisePermission) {
            preciseSwitch.setChecked(false);
            preciseSwitch.setEnabled(false);
        } else {
            preciseSwitch.setEnabled(true);
        }

        FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(this);
        client.getCurrentLocation(priority, new CancellationTokenSource().getToken())
                .addOnSuccessListener(location -> {
                    if (location != null) {
                        onLocationFound(location.getLatitude(), location.getLongitude(), precisePermission);
                        return;
                    }
                    // No fresh position: fall back to the last known one.
                    client.getLastLocation().addOnSuccessListener(last -> {
                        if (last != null) {
                            onLocationFound(last.getLatitude(), last.getLongitude(), precisePermission);
                        } else {
                            locationText.setText(R.string.publish_location_unavailable);
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Location failed", e);
                    locationText.setText(R.string.publish_location_unavailable);
                });
    }

    private void onLocationFound(double lat, double lng, boolean precisePermission) {
        latitude = lat;
        longitude = lng;
        String coordinates = LocationUtils.format(lat, lng);
        locationText.setText(precisePermission
                ? coordinates
                : getString(R.string.publish_location_approximate, coordinates));
        suggestPlaceName(lat, lng);
    }
    /** Proposes a street address for the current position (free Android Geocoder, no API key). */
    @SuppressWarnings("deprecation") // synchronous getFromLocation is the only option below Android 13
    private void suggestPlaceName(double lat, double lng) {
        if (!Geocoder.isPresent()) return;
        Geocoder geocoder = new Geocoder(this, Locale.FRANCE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocation(lat, lng, 1,
                    addresses -> runOnUiThread(() -> applyPlaceSuggestion(addresses)));
        } else {
            executor.execute(() -> {
                try {
                    List<Address> addresses = geocoder.getFromLocation(lat, lng, 1);
                    runOnUiThread(() -> applyPlaceSuggestion(addresses));
                } catch (IOException e) {
                    Log.w(TAG, "Geocoder failed", e);
                }
            });
        }
    }

    /** Suggests the place names already used by other publications. */
    private void loadPlaceSuggestions() {
        photoRepository.getFilterOptions(new Callback<FilterOptions>() {
            @Override
            public void onSuccess(FilterOptions options) {
                if (!isFinishing()) placeInput.setSimpleItems(options.placeNames.toArray(new String[0]));
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Place suggestions loading failed", e);
            }
        });
    }

    /** Fills the place field with the address, only if the user has not typed anything. */
    private void applyPlaceSuggestion(List<Address> addresses) {
        if (isFinishing() || addresses == null || addresses.isEmpty()) return;
        Address address = addresses.get(0);
        String street = address.getThoroughfare();
        String number = address.getSubThoroughfare();
        String suggestion = street != null
                ? (number != null ? number + " " + street : street)
                : address.getAddressLine(0);
        if (TextUtils.isEmpty(suggestion)) return;

        if (TextUtils.isEmpty(textOf(placeInput))) {
            placeInput.setText(suggestion, false);
            placeLayout.setHelperText(getString(R.string.publish_place_suggested));
        }
    }

    // ----------------------------------------------------------------- date

    private void showDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(this,
                (picker, year, month, day) -> {
                    takenAt.set(year, month, day);
                    updateDateButton();
                },
                takenAt.get(Calendar.YEAR), takenAt.get(Calendar.MONTH), takenAt.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis()); // no future dates
        dialog.show();
    }

    private void updateDateButton() {
        dateButton.setText(getString(R.string.publish_taken_on, DateUtils.formatDate(takenAt.getTime())));
    }

    // ------------------------------------------------------------- species

    private void identifySpecies() {
        if (selectedImageUri == null) {
            Toast.makeText(this, R.string.publish_error_no_image, Toast.LENGTH_LONG).show();
            return;
        }
        if (!speciesRepository.isPlantNetConfigured()) {
            Toast.makeText(this, R.string.identify_error_no_key, Toast.LENGTH_LONG).show();
            return;
        }
        setIdentifying(true);
        Uri imageUri = selectedImageUri;

        // Image decoding and compression run off the main thread.
        executor.execute(() -> {
            try {
                Bitmap bitmap = ImageUtils.loadScaledBitmap(getContentResolver(), imageUri, ImageUtils.FULL_MAX_SIZE_PX);
                byte[] jpeg = ImageUtils.compressJpeg(bitmap, ImageUtils.FULL_MAX_BYTES);
                runOnUiThread(() -> speciesRepository.identify(jpeg, new Callback<List<SpeciesSuggestion>>() {
                    @Override
                    public void onSuccess(List<SpeciesSuggestion> suggestions) {
                        if (isFinishing()) return;
                        setIdentifying(false);
                        showSuggestions(suggestions);
                    }

                    @Override
                    public void onError(Exception e) {
                        if (isFinishing()) return;
                        onIdentifyError(e);
                    }
                }));
            } catch (Exception e) {
                runOnUiThread(() -> onIdentifyError(e));
            }
        });
    }

    private void showSuggestions(List<SpeciesSuggestion> suggestions) {
        String[] labels = new String[suggestions.size()];
        for (int i = 0; i < suggestions.size(); i++) {
            labels[i] = labelOf(suggestions.get(i));
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.identify_dialog_title)
                .setItems(labels, (dialog, which) -> setSelectedSpecies(suggestions.get(which)))
                .setNegativeButton(R.string.identify_none, (dialog, which) -> setSelectedSpecies(null))
                .show();
    }

    private void setSelectedSpecies(@Nullable SpeciesSuggestion species) {
        selectedSpecies = species;
        if (species == null) {
            speciesText.setText(R.string.publish_species_none);
            identifyButton.setText(R.string.publish_identify);
        } else {
            speciesText.setText(labelOf(species));
            identifyButton.setText(R.string.publish_identify_again);
        }
    }

    private String labelOf(SpeciesSuggestion species) {
        int percent = (int) Math.round(species.score * 100);
        return TextUtils.isEmpty(species.commonName)
                ? getString(R.string.publish_species_selected, species.scientificName, percent)
                : getString(R.string.publish_species_selected_with_common,
                species.commonName, species.scientificName, percent);
    }

    private void onIdentifyError(Exception e) {
        Log.e(TAG, "Identification failed", e);
        setIdentifying(false);
        int message = R.string.identify_error;
        if (e instanceof SpeciesRepository.NoSpeciesFoundException) {
            message = R.string.identify_error_not_found;
        } else if (e instanceof SpeciesRepository.QuotaExceededException) {
            message = R.string.identify_error_quota;
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void setIdentifying(boolean identifying) {
        identifyButton.setEnabled(!identifying);
        if (identifying) {
            identifyButton.setText(R.string.publish_identify_in_progress);
        } else {
            identifyButton.setText(selectedSpecies == null
                    ? R.string.publish_identify : R.string.publish_identify_again);
        }
    }

    // -------------------------------------------------------------- publish

    private VoiceNoteFragment voiceNoteFragment() {
        return (VoiceNoteFragment) getSupportFragmentManager().findFragmentByTag(TAG_VOICE_NOTE);
    }

    private void attemptPublish() {
        placeLayout.setError(null);

        VoiceNoteFragment voiceNote = voiceNoteFragment();
        if (voiceNote != null && voiceNote.isRecording()) {
            Toast.makeText(this, R.string.publish_error_recording, Toast.LENGTH_LONG).show();
            return;
        }

        if (selectedImageUri == null) {
            Toast.makeText(this, R.string.publish_error_no_image, Toast.LENGTH_LONG).show();
            return;
        }
        if (latitude == null || longitude == null) {
            Toast.makeText(this, R.string.publish_error_no_location, Toast.LENGTH_LONG).show();
            return;
        }
        String placeName = textOf(placeInput);
        if (TextUtils.isEmpty(placeName)) {
            placeLayout.setError(getString(R.string.error_required));
            return;
        }

        setLoading(true);
        Uri imageUri = selectedImageUri;

        // Image processing is slow: do it off the main thread.
        executor.execute(() -> {
            try {
                Bitmap full = ImageUtils.loadScaledBitmap(getContentResolver(), imageUri, ImageUtils.FULL_MAX_SIZE_PX);
                byte[] fullJpeg = ImageUtils.compressJpeg(full, ImageUtils.FULL_MAX_BYTES);
                Bitmap thumb = ImageUtils.scaleDown(full, ImageUtils.THUMB_MAX_SIZE_PX);
                byte[] thumbJpeg = ImageUtils.compressJpeg(thumb, ImageUtils.THUMB_MAX_BYTES);

                String fullBase64 = ImageUtils.toBase64(fullJpeg);
                String thumbBase64 = ImageUtils.toBase64(thumbJpeg);
                Log.d(TAG, "Image ready: full=" + fullJpeg.length + " B, thumb=" + thumbJpeg.length + " B");

                runOnUiThread(() -> saveImageThenPhoto(fullBase64, fullJpeg.length, thumbBase64, placeName));
            } catch (Exception e) {
                Log.e(TAG, "Image processing failed", e);
                runOnUiThread(() -> onPublishError(e));
            }
        });
    }

    private void saveImageThenPhoto(String fullBase64, long fullSize, String thumbBase64, String placeName) {
        mediaRepository.saveMedia(FirestoreContract.MEDIA_IMAGE, fullBase64, fullSize, 0,
                new Callback<String>() {
                    @Override
                    public void onSuccess(String imageId) {
                        saveVoiceNoteThenPhoto(imageId, thumbBase64, placeName);
                    }

                    @Override
                    public void onError(Exception e) {
                        onPublishError(e);
                    }
                });
    }

    /** Uploads the optional voice note to "media", then creates the photo document. */
    private void saveVoiceNoteThenPhoto(String imageId, String thumbBase64, String placeName) {
        VoiceNoteFragment voiceNote = voiceNoteFragment();
        File file = voiceNote != null ? voiceNote.getRecordedFile() : null;
        if (file == null) {
            voiceNoteId = null;
            voiceNoteDurationSec = 0;
            createPhoto(imageId, thumbBase64, placeName);
            return;
        }
        long durationSec = voiceNote.getDurationSec();

        executor.execute(() -> {
            try {
                byte[] audio = Files.readAllBytes(file.toPath());
                String audioBase64 = ImageUtils.toBase64(audio);
                runOnUiThread(() -> mediaRepository.saveMedia(FirestoreContract.MEDIA_AUDIO, audioBase64,
                        audio.length, durationSec, new Callback<String>() {
                            @Override
                            public void onSuccess(String audioId) {
                                voiceNoteId = audioId;
                                voiceNoteDurationSec = durationSec;
                                createPhoto(imageId, thumbBase64, placeName);
                            }

                            @Override
                            public void onError(Exception e) {
                                onPublishError(e);
                            }
                        }));
            } catch (Exception e) {
                Log.e(TAG, "Voice note reading failed", e);
                runOnUiThread(() -> onPublishError(e));
            }
        });
    }

    private void createPhoto(String imageId, String thumbBase64, String placeName) {
        boolean precise = preciseSwitch.isChecked();

        Photo photo = new Photo();
        photo.authorId = authRepository.getUid();
        photo.authorName = authRepository.getDisplayName();
        photo.thumbnailBase64 = thumbBase64;
        photo.imageId = imageId;
        photo.description = textOf(descriptionInput);
        photo.howToGetThere = textOf(howToGetThereInput);
        photo.site = siteGroup.getCheckedRadioButtonId() == R.id.site_jardin
                ? FirestoreContract.SITE_JARDIN_PLANTES
                : FirestoreContract.SITE_TRIOLET;
        photo.placeName = placeName;
        photo.preciseLocation = precise;
        photo.latitude = precise ? latitude : LocationUtils.roundForPrivacy(latitude);
        photo.longitude = precise ? longitude : LocationUtils.roundForPrivacy(longitude);
        photo.takenAt = new Timestamp(takenAt.getTime());
        if (selectedSpecies != null) {
            photo.speciesScientificName = selectedSpecies.scientificName;
            photo.speciesCommonName = selectedSpecies.commonName;
            photo.family = selectedSpecies.family;
            photo.identificationScore = selectedSpecies.score;
            photo.gbifKey = selectedSpecies.gbifKey;
            photo.audioId = voiceNoteId;
            photo.audioDurationSec = voiceNoteDurationSec;
        }

        photoRepository.createPhoto(photo, new Callback<String>() {
            @Override
            public void onSuccess(String photoId) {
                Log.d(TAG, "Photo published: " + photoId);
                setLoading(false);
                Toast.makeText(PublishActivity.this, R.string.publish_success, Toast.LENGTH_SHORT).show();
                PhotoDetailActivity.start(PublishActivity.this, photoId);

                finish();
            }

            @Override
            public void onError(Exception e) {
                onPublishError(e);
            }
        });
    }

    private void onPublishError(Exception e) {
        Log.e(TAG, "Publish failed", e);
        setLoading(false);
        Toast.makeText(this, R.string.publish_error, Toast.LENGTH_LONG).show();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        publishButton.setEnabled(!loading);
    }

    private static String textOf(TextView input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
