package com.example.plantshare.ui.notifications;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.plantshare.R;
import com.example.plantshare.model.AppNotification;
import com.example.plantshare.util.ImageUtils;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Rows of the recent notifications screen. */
public class NotificationAdapter extends RecyclerView.Adapter<NotificationAdapter.Holder> {

    public interface OnNotificationClick {
        void onClick(AppNotification notification);
    }

    private final List<AppNotification> items = new ArrayList<>();
    private final OnNotificationClick listener;
    private final DateFormat dateFormat =
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.FRANCE);

    public NotificationAdapter(OnNotificationClick listener) {
        this.listener = listener;
    }

    public void submit(List<AppNotification> notifications) {
        items.clear();
        items.addAll(notifications);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        AppNotification notification = items.get(position);
        holder.title.setText(notification.title);
        holder.text.setText(notification.text);
        holder.date.setText(notification.createdAt != null
                ? dateFormat.format(notification.createdAt.toDate())
                : "");
        if (TextUtils.isEmpty(notification.thumbnailBase64)) {
            holder.thumbnail.setImageDrawable(null);
        } else {
            Glide.with(holder.thumbnail)
                    .load(ImageUtils.fromBase64(notification.thumbnailBase64))
                    .centerCrop()
                    .into(holder.thumbnail);
        }
        holder.itemView.setOnClickListener(v -> listener.onClick(notification));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView thumbnail;
        final TextView title;
        final TextView text;
        final TextView date;

        Holder(@NonNull View itemView) {
            super(itemView);
            thumbnail = itemView.findViewById(R.id.notification_thumbnail);
            title = itemView.findViewById(R.id.notification_title);
            text = itemView.findViewById(R.id.notification_text);
            date = itemView.findViewById(R.id.notification_date);
        }
    }
}
