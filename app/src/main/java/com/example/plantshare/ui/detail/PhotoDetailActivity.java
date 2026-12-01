package com.example.plantshare.ui.detail;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.FollowRepository;
import com.example.plantshare.data.MediaRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.data.SpeciesRepository;
import com.example.plantshare.model.GbifInfo;
import com.example.plantshare.model.Media;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.auth.LoginActivity;
import com.example.plantshare.util.DateUtils;
import com.example.plantshare.util.ImageUtils;
import com.example.plantshare.util.LocationUtils;
import com.example.plantshare.util.MapUtils;
import com.example.plantshare.util.VoicePlayer;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import org.osmdroid.views.MapView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Detail screen of one photo: full image, place, location precision, dates,
 * author (with follow buttons), species (Pl@ntNet and GBIF), voice note, texts and a mini-map, followed by likes, reports and comments.
 * Visible to everyone, anonymous visitors included.
 */
public class PhotoDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PHOTO_ID = "photo_id";
    private static final String TAG = "PhotoDetailActivity";

    private final AuthRepository authRepository = new AuthRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();
    private final MediaRepository mediaRepository = new MediaRepository();
    private final SpeciesRepository speciesRepository = new SpeciesRepository();
    private final FollowRepository followRepository = new FollowRepository();

    private MaterialToolbar toolbar;
    private ProgressBar progress;
    private TextView errorText;
    private View content;
    private ImageView photoImage;
    private TextView titleText;
    private TextView placeText;
    private TextView locationText;
    private TextView takenAtText;
    private TextView authorText;
    private View descriptionSection;
    private TextView descriptionText;
    private View howToGetThereSection;
    private TextView howToGetThereText;
    private MaterialButton followAuthorButton;
    private MaterialButton followPlaceButton;
    private View speciesCard;
    private TextView speciesScientificNameText;
    private TextView speciesFamilyText;
    private TextView speciesScoreText;
    private TextView gbifStatusText;
    private TextView gbifDetailsText;
    private View gbifButton;
    private View voiceCard;
    private MaterialButton voicePlayButton;
    private LinearProgressIndicator voiceProgress;
    private TextView voiceDurationText;
    private View miniMapCard;
    private MapView miniMap;

    private String photoId;

    @Nullable private Photo currentPhoto;
    private boolean followingAuthor;
    private boolean followingPlace;

    private VoicePlayer voicePlayer;
    @Nullable private String audioId;
    private long audioDurationSec;
    @Nullable private File voiceFile;
    private boolean voiceLoading;

    /** Opens the detail screen of the given photo. */
    public static void start(Context context, String photoId) {
        Intent intent = new Intent(context, PhotoDetailActivity.class);
        intent.putExtra(EXTRA_PHOTO_ID, photoId);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo_detail);
        bindViews();

        photoId = getIntent().getStringExtra(EXTRA_PHOTO_ID);
        if (photoId == null) {
            finish();
            return;
        }
        loadPhoto();

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.interactions_container, InteractionsFragment.newInstance(photoId))
                    .commit();
        }
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        progress = findViewById(R.id.progress);
        errorText = findViewById(R.id.error_text);
        content = findViewById(R.id.content);
        photoImage = findViewById(R.id.photo_image);
        titleText = findViewById(R.id.photo_title);
        placeText = findViewById(R.id.photo_place);
        locationText = findViewById(R.id.photo_location);
        takenAtText = findViewById(R.id.photo_taken_at);
        authorText = findViewById(R.id.photo_author);
        descriptionSection = findViewById(R.id.description_section);
        descriptionText = findViewById(R.id.photo_description);
        howToGetThereSection = findViewById(R.id.how_to_get_there_section);
        howToGetThereText = findViewById(R.id.photo_how_to_get_there);
        followAuthorButton = findViewById(R.id.follow_author_button);
        followPlaceButton = findViewById(R.id.follow_place_button);
        followAuthorButton.setOnClickListener(v -> toggleFollowAuthor());
        followPlaceButton.setOnClickListener(v -> toggleFollowPlace());
        speciesCard = findViewById(R.id.species_card);
        speciesScientificNameText = findViewById(R.id.species_scientific_name);
        speciesFamilyText = findViewById(R.id.species_family);
        speciesScoreText = findViewById(R.id.species_score);
        gbifStatusText = findViewById(R.id.gbif_status);
        gbifDetailsText = findViewById(R.id.gbif_details);
        gbifButton = findViewById(R.id.gbif_button);
        voiceCard = findViewById(R.id.voice_card);
        voicePlayButton = findViewById(R.id.voice_play_button);
        voiceProgress = findViewById(R.id.voice_progress);
        voiceDurationText = findViewById(R.id.voice_duration);
        voicePlayButton.setOnClickListener(v -> onVoiceClicked());
        voicePlayer = new VoicePlayer(new VoicePlayer.Listener() {
            @Override
            public void onPlayingChanged(boolean playing) {
                voicePlayButton.setIconResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                voicePlayButton.setContentDescription(getString(playing ? R.string.voice_pause : R.string.voice_play));
            }

            @Override
            public void onProgress(int positionMs, int durationMs) {
                if (durationMs <= 0) return;
                voiceProgress.setProgress((int) (positionMs * 1000L / durationMs));
                voiceDurationText.setText(getString(R.string.detail_voice_position,
                        VoicePlayer.formatDuration(positionMs / 1000),
                        VoicePlayer.formatDuration(Math.round(durationMs / 1000.0))));
            }
        });
        miniMapCard = findViewById(R.id.mini_map_card);
        miniMap = findViewById(R.id.mini_map);
    }

    private void loadPhoto() {
        progress.setVisibility(View.VISIBLE);
        content.setVisibility(View.GONE);
        errorText.setVisibility(View.GONE);

        photoRepository.getPhoto(photoId, new Callback<Photo>() {
            @Override
            public void onSuccess(Photo photo) {
                if (isFinishing()) return;
                progress.setVisibility(View.GONE);
                content.setVisibility(View.VISIBLE);
                showPhoto(photo);
                loadFullImage(photo.imageId);
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing()) return;
                Log.e(TAG, "Photo loading failed", e);
                progress.setVisibility(View.GONE);
                errorText.setVisibility(View.VISIBLE);
            }
        });
    }

    private void showPhoto(Photo photo) {
        String title = titleOf(photo);
        toolbar.setTitle(title);
        titleText.setText(title);

        // Thumbnail first (already in the document), replaced by the full image when loaded.
        if (!TextUtils.isEmpty(photo.thumbnailBase64)) {
            Glide.with(this).load(ImageUtils.fromBase64(photo.thumbnailBase64)).into(photoImage);
        }

        String site = getString(FirestoreContract.SITE_JARDIN_PLANTES.equals(photo.site)
                ? R.string.site_jardin_plantes
                : R.string.site_triolet);
        placeText.setText(getString(R.string.photo_place_and_site, nullToEmpty(photo.placeName), site));

        String coordinates = LocationUtils.format(photo.latitude, photo.longitude);
        locationText.setText(photo.preciseLocation
                ? getString(R.string.detail_location_exact, coordinates)
                : getString(R.string.detail_location_approximate, coordinates));

        takenAtText.setText(photo.takenAt != null
                ? getString(R.string.detail_taken_on, DateUtils.formatDate(photo.takenAt.toDate()))
                : "");

        String publishedOn = photo.createdAt != null ? DateUtils.formatDate(photo.createdAt.toDate()) : "";
        boolean isMine = photo.authorId != null && photo.authorId.equals(authRepository.getUid());
        authorText.setText(isMine
                ? getString(R.string.detail_published_by_you, publishedOn)
                : getString(R.string.detail_published_by, nullToEmpty(photo.authorName), publishedOn));

        currentPhoto = photo;
        refreshFollowState();
        showSpecies(photo);
        showVoiceNote(photo);
        showOptionalSection(descriptionSection, descriptionText, photo.description);
        showOptionalSection(howToGetThereSection, howToGetThereText, photo.howToGetThere);
        showMiniMap(photo);
    }

    @Override
    protected void onResume() {
        super.onResume();
        miniMap.onResume();
        // The user may come back from the login screen.
        if (currentPhoto != null) refreshFollowState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        miniMap.onPause();
        voicePlayer.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (voicePlayer != null) voicePlayer.release();
    }

    // -------------------------------------------------------------- follows

    private boolean isMine(Photo photo) {
        return photo.authorId != null && photo.authorId.equals(authRepository.getUid());
    }

    private String placeKeyOf(Photo photo) {
        return FollowRepository.placeKey(photo.site, photo.placeName);
    }

    /** Reads whether the author and the place are followed and updates both buttons. */
    private void refreshFollowState() {
        Photo photo = currentPhoto;
        if (photo == null) return;
        followAuthorButton.setVisibility(isMine(photo) ? View.GONE : View.VISIBLE);
        followingAuthor = false;
        followingPlace = false;
        updateFollowButtons();
        if (!authRepository.isRegistered()) return;

        if (!isMine(photo) && photo.authorId != null) {
            followRepository.isFollowing(FirestoreContract.FOLLOW_AUTHOR, photo.authorId, new Callback<Boolean>() {
                @Override
                public void onSuccess(Boolean following) {
                    followingAuthor = following;
                    updateFollowButtons();
                }

                @Override
                public void onError(Exception e) {
                    Log.w(TAG, "Follow state loading failed", e);
                }
            });
        }
        followRepository.isFollowing(FirestoreContract.FOLLOW_PLACE, placeKeyOf(photo), new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean following) {
                followingPlace = following;
                updateFollowButtons();
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Follow state loading failed", e);
            }
        });
    }

    private void updateFollowButtons() {
        followAuthorButton.setText(followingAuthor ? R.string.following_author : R.string.follow_author);
        followAuthorButton.setIconResource(followingAuthor ? R.drawable.ic_check : R.drawable.ic_bell);
        followPlaceButton.setText(followingPlace ? R.string.following_place : R.string.follow_place);
        followPlaceButton.setIconResource(followingPlace ? R.drawable.ic_check : R.drawable.ic_bell);
    }

    /** Anonymous visitors are sent to the login screen. */
    private boolean requireAccount() {
        if (authRepository.isRegistered()) return true;
        Toast.makeText(this, R.string.follow_login_required, Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, LoginActivity.class));
        return false;
    }

    private void toggleFollowAuthor() {
        Photo photo = currentPhoto;
        if (photo == null || photo.authorId == null || !requireAccount()) return;
        boolean follow = !followingAuthor;
        followAuthorButton.setEnabled(false);
        Callback<Void> callback = new Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                followAuthorButton.setEnabled(true);
                followingAuthor = follow;
                updateFollowButtons();
                Toast.makeText(PhotoDetailActivity.this,
                        follow ? R.string.follow_author_done : R.string.unfollow_done, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(Exception e) {
                Log.e(TAG, "Follow author failed", e);
                followAuthorButton.setEnabled(true);
                Toast.makeText(PhotoDetailActivity.this, R.string.error_generic, Toast.LENGTH_SHORT).show();
            }
        };
        if (follow) {
            followRepository.follow(FirestoreContract.FOLLOW_AUTHOR, photo.authorId,
                    nullToEmpty(photo.authorName), callback);
        } else {
            followRepository.unfollow(FirestoreContract.FOLLOW_AUTHOR, photo.authorId, callback);
        }
    }

    private void toggleFollowPlace() {
        Photo photo = currentPhoto;
        if (photo == null || !requireAccount()) return;
        boolean follow = !followingPlace;
        followPlaceButton.setEnabled(false);
        Callback<Void> callback = new Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                followPlaceButton.setEnabled(true);
                followingPlace = follow;
                updateFollowButtons();
                Toast.makeText(PhotoDetailActivity.this,
                        follow ? R.string.follow_place_done : R.string.unfollow_done, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(Exception e) {
                Log.e(TAG, "Follow place failed", e);
                followPlaceButton.setEnabled(true);
                Toast.makeText(PhotoDetailActivity.this, R.string.error_generic, Toast.LENGTH_SHORT).show();
            }
        };
        if (follow) {
            followRepository.follow(FirestoreContract.FOLLOW_PLACE, placeKeyOf(photo),
                    nullToEmpty(photo.placeName), callback);
        } else {
            followRepository.unfollow(FirestoreContract.FOLLOW_PLACE, placeKeyOf(photo), callback);
        }
    }

    // ---------------------------------------------------------- voice note

    private void showVoiceNote(Photo photo) {
        if (!photo.hasVoiceNote()) {
            voiceCard.setVisibility(View.GONE);
            return;
        }
        audioId = photo.audioId;
        audioDurationSec = photo.audioDurationSec;
        voiceDurationText.setText(VoicePlayer.formatDuration(audioDurationSec));
        voiceProgress.setProgress(0);
        voiceCard.setVisibility(View.VISIBLE);
    }

    /** The audio is downloaded on the first tap, then played from a cache file. */
    private void onVoiceClicked() {
        if (voiceFile != null) {
            voicePlayer.toggle(voiceFile);
            return;
        }
        if (voiceLoading || TextUtils.isEmpty(audioId)) return;
        voiceLoading = true;
        voicePlayButton.setEnabled(false);
        voiceDurationText.setText(R.string.detail_voice_loading);

        String requestedId = audioId;
        mediaRepository.getMedia(requestedId, new Callback<Media>() {
            @Override
            public void onSuccess(Media media) {
                if (isFinishing() || isDestroyed()) return;
                voiceLoading = false;
                voicePlayButton.setEnabled(true);
                voiceDurationText.setText(VoicePlayer.formatDuration(audioDurationSec));
                try {
                    voiceFile = writeVoiceFile(requestedId, media.dataBase64);
                    voicePlayer.toggle(voiceFile);
                } catch (Exception e) {
                    onVoiceError(e);
                }
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                voiceLoading = false;
                voicePlayButton.setEnabled(true);
                voiceDurationText.setText(VoicePlayer.formatDuration(audioDurationSec));
                onVoiceError(e);
            }
        });
    }

    private File writeVoiceFile(String mediaId, @Nullable String base64) throws IOException {
        if (TextUtils.isEmpty(base64)) throw new IOException("Empty audio media " + mediaId);
        File directory = new File(getCacheDir(), "voice");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Cannot create " + directory);
        File file = new File(directory, mediaId + ".m4a");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(ImageUtils.fromBase64(base64));
        }
        return file;
    }

    private void onVoiceError(Exception e) {
        Log.e(TAG, "Voice note loading failed", e);
        Toast.makeText(this, R.string.detail_voice_error, Toast.LENGTH_SHORT).show();
    }

    /** Static map centred on the photo, with its pin and, if approximate, its area. */
    private void showMiniMap(Photo photo) {
        MapUtils.setup(miniMap);
        miniMap.setMultiTouchControls(false);
        miniMap.setOnTouchListener((v, event) -> true); // display only
        miniMap.getController().setZoom(photo.preciseLocation ? 18.0 : 17.0);
        miniMap.getController().setCenter(MapUtils.positionOf(photo));
        MapUtils.addApproximateArea(miniMap, photo);
        MapUtils.addPhotoMarker(miniMap, photo);
        miniMapCard.setVisibility(View.VISIBLE);
    }

    /** Species chosen at publication time; hidden when the author did not identify the plant. */
    private void showSpecies(Photo photo) {
        if (!photo.hasSpecies()) {
            speciesCard.setVisibility(View.GONE);
            return;
        }
        speciesCard.setVisibility(View.VISIBLE);
        speciesScientificNameText.setText(photo.speciesScientificName);

        if (TextUtils.isEmpty(photo.family)) {
            speciesFamilyText.setVisibility(View.GONE);
        } else {
            speciesFamilyText.setVisibility(View.VISIBLE);
            speciesFamilyText.setText(getString(R.string.detail_species_family, photo.family));
        }

        int percent = (int) Math.round(photo.identificationScore * 100);
        speciesScoreText.setText(getString(R.string.detail_species_identified_by, percent));

        if (photo.gbifKey <= 0) {
            gbifStatusText.setVisibility(View.GONE);
            return;
        }
        long key = photo.gbifKey;
        gbifButton.setOnClickListener(v -> startActivity(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.gbif.org/species/" + key))));
        gbifButton.setVisibility(View.VISIBLE);
        loadGbifInfo(key);
    }

    private void loadGbifInfo(long speciesKey) {
        gbifStatusText.setVisibility(View.VISIBLE);
        gbifStatusText.setText(R.string.detail_gbif_loading);
        gbifDetailsText.setVisibility(View.GONE);

        speciesRepository.getGbifInfo(speciesKey, new Callback<GbifInfo>() {
            @Override
            public void onSuccess(GbifInfo info) {
                if (isFinishing() || isDestroyed()) return;
                String details = formatGbifInfo(info);
                if (TextUtils.isEmpty(details)) {
                    gbifStatusText.setText(R.string.detail_gbif_error);
                    return;
                }
                gbifStatusText.setText(R.string.detail_gbif_source);
                gbifDetailsText.setText(details);
                gbifDetailsText.setVisibility(View.VISIBLE);
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                Log.w(TAG, "GBIF loading failed", e);
                gbifStatusText.setText(R.string.detail_gbif_error);
            }
        });
    }

    /** One line per available GBIF field. */
    private String formatGbifInfo(GbifInfo info) {
        List<String> lines = new ArrayList<>();
        if (!TextUtils.isEmpty(info.frenchName)) {
            lines.add(getString(R.string.detail_gbif_french_name, info.frenchName));
        }
        if (!TextUtils.isEmpty(info.order)) {
            lines.add(getString(R.string.detail_gbif_order, info.order));
        }
        if (!TextUtils.isEmpty(info.kingdom)) {
            lines.add(getString(R.string.detail_gbif_kingdom, info.kingdom));
        }
        if (info.occurrencesInFrance >= 0) {
            lines.add(getString(R.string.detail_gbif_occurrences,
                    NumberFormat.getIntegerInstance(Locale.FRANCE).format(info.occurrencesInFrance)));
        }
        return TextUtils.join("\n", lines);
    }

    /** Loads the 1024 px image from the "media" collection. */
    private void loadFullImage(@Nullable String imageId) {
        if (TextUtils.isEmpty(imageId)) return;
        mediaRepository.getMedia(imageId, new Callback<Media>() {
            @Override
            public void onSuccess(Media media) {
                if (isFinishing() || isDestroyed() || TextUtils.isEmpty(media.dataBase64)) return;
                Glide.with(PhotoDetailActivity.this)
                        .load(ImageUtils.fromBase64(media.dataBase64))
                        .into(photoImage);
            }

            @Override
            public void onError(Exception e) {
                // The thumbnail stays displayed.
                Log.w(TAG, "Full image loading failed", e);
            }
        });
    }

    private static void showOptionalSection(View section, TextView textView, @Nullable String value) {
        if (TextUtils.isEmpty(value)) {
            section.setVisibility(View.GONE);
        } else {
            section.setVisibility(View.VISIBLE);
            textView.setText(value);
        }
    }

    private static String titleOf(Photo photo) {
        if (!TextUtils.isEmpty(photo.speciesCommonName)) return photo.speciesCommonName;
        if (!TextUtils.isEmpty(photo.speciesScientificName)) return photo.speciesScientificName;
        return nullToEmpty(photo.placeName);
    }

    private static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
