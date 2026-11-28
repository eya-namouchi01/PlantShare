package com.example.plantshare.ui.discover;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.plantshare.R;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.model.Photo;
import com.example.plantshare.util.DateUtils;
import com.example.plantshare.util.ImageUtils;

import java.util.ArrayList;
import java.util.List;

/** Shows photos either as a grid of thumbnails or as a detailed list. */
public class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.PhotoViewHolder> {

    public static final int MODE_GRID = 0;
    public static final int MODE_LIST = 1;

    /** Called when the user taps a photo. */
    public interface OnPhotoClickListener {
        void onPhotoClick(Photo photo);
    }

    private final List<Photo> photos = new ArrayList<>();
    private int displayMode = MODE_GRID;
    @Nullable
    private OnPhotoClickListener clickListener;
    @Nullable
    private String currentUserId;

    public void setPhotos(List<Photo> newPhotos) {
        photos.clear();
        photos.addAll(newPhotos);
        notifyDataSetChanged();
    }

    /** Ids of the displayed photos, in display order. */
    public List<String> getPhotoIds() {
        List<String> ids = new ArrayList<>();
        for (Photo photo : photos) ids.add(photo.id);
        return ids;
    }

    /** Uid of the signed-in user, used to label their own photos. */
    public void setCurrentUserId(@Nullable String uid) {
        currentUserId = uid;
        notifyDataSetChanged();
    }

    public void setDisplayMode(int mode) {
        if (mode != displayMode) {
            displayMode = mode;
            notifyDataSetChanged();
        }
    }

    public int getDisplayMode() {
        return displayMode;
    }

    public void setOnPhotoClickListener(@Nullable OnPhotoClickListener listener) {
        clickListener = listener;
    }

    @Override
    public int getItemViewType(int position) {
        return displayMode;
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = viewType == MODE_LIST ? R.layout.item_photo_list : R.layout.item_photo_grid;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new PhotoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        holder.bind(photos.get(position), clickListener, currentUserId);
    }

    static class PhotoViewHolder extends RecyclerView.ViewHolder {

        private final ImageView thumbnail;
        private final TextView title;
        // List mode only (null in grid mode)
        @Nullable private final TextView subtitle;
        @Nullable private final TextView meta;
        @Nullable private final TextView likeCount;
        @Nullable private final TextView commentCount;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            thumbnail = itemView.findViewById(R.id.photo_thumbnail);
            title = itemView.findViewById(R.id.photo_title);
            subtitle = itemView.findViewById(R.id.photo_subtitle);
            meta = itemView.findViewById(R.id.photo_meta);
            likeCount = itemView.findViewById(R.id.photo_like_count);
            commentCount = itemView.findViewById(R.id.photo_comment_count);
        }

        void bind(Photo photo, @Nullable OnPhotoClickListener listener, @Nullable String currentUserId) {
            // Thumbnail: Base64 JPEG decoded by Glide off the main thread.
            if (photo.thumbnailBase64 != null && !photo.thumbnailBase64.isEmpty()) {
                Glide.with(thumbnail)
                        .load(ImageUtils.fromBase64(photo.thumbnailBase64))
                        .centerCrop()
                        .into(thumbnail);
            } else {
                Glide.with(thumbnail).clear(thumbnail);
                thumbnail.setImageDrawable(null);
            }

            title.setText(titleOf(photo));

            if (subtitle != null) {
                subtitle.setText(itemView.getContext().getString(R.string.photo_place_and_site,
                        nullToEmpty(photo.placeName), siteLabel(photo)));
            }
            if (meta != null) {
                String date = photo.takenAt != null ? DateUtils.formatDate(photo.takenAt.toDate()) : "";
                boolean isMine = currentUserId != null && currentUserId.equals(photo.authorId);
                meta.setText(isMine
                        ? itemView.getContext().getString(R.string.photo_by_you_and_date, date)
                        : itemView.getContext().getString(R.string.photo_author_and_date,
                                nullToEmpty(photo.authorName), date));
            }
            if (likeCount != null) likeCount.setText(String.valueOf(photo.likeCount));
            if (commentCount != null) commentCount.setText(String.valueOf(photo.commentCount));

            itemView.setOnClickListener(listener == null ? null : v -> listener.onPhotoClick(photo));
        }

        /** Species name when known, otherwise the place name. */
        private String titleOf(Photo photo) {
            if (photo.speciesCommonName != null && !photo.speciesCommonName.isEmpty()) {
                return photo.speciesCommonName;
            }
            if (photo.speciesScientificName != null && !photo.speciesScientificName.isEmpty()) {
                return photo.speciesScientificName;
            }
            return nullToEmpty(photo.placeName);
        }

        private String siteLabel(Photo photo) {
            return itemView.getContext().getString(
                    FirestoreContract.SITE_JARDIN_PLANTES.equals(photo.site)
                            ? R.string.site_jardin_plantes
                            : R.string.site_triolet);
        }

        private static String nullToEmpty(@Nullable String value) {
            return value == null ? "" : value;
        }
    }
}
