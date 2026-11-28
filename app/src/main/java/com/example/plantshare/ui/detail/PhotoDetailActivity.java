package com.example.plantshare.ui.detail;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.MediaRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.Media;
import com.example.plantshare.model.Photo;
import com.example.plantshare.util.DateUtils;
import com.example.plantshare.util.ImageUtils;
import com.example.plantshare.util.LocationUtils;
import com.example.plantshare.util.MapUtils;
import com.google.android.material.appbar.MaterialToolbar;

import org.osmdroid.views.MapView;

/**
 * Detail screen of one photo: full image, place, location precision, dates,
 * author, texts and a mini-map, followed by likes, reports and comments.
 * Visible to everyone, anonymous visitors included.
 */
public class PhotoDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PHOTO_ID = "photo_id";
    private static final String TAG = "PhotoDetailActivity";

    private final AuthRepository authRepository = new AuthRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();
    private final MediaRepository mediaRepository = new MediaRepository();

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
    private View miniMapCard;
    private MapView miniMap;

    private String photoId;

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

        showOptionalSection(descriptionSection, descriptionText, photo.description);
        showOptionalSection(howToGetThereSection, howToGetThereText, photo.howToGetThere);
        showMiniMap(photo);
    }

    @Override
    protected void onResume() {
        super.onResume();
        miniMap.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        miniMap.onPause();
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
