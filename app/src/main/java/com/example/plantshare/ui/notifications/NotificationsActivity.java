package com.example.plantshare.ui.notifications;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.NotificationRepository;
import com.example.plantshare.model.AppNotification;
import com.example.plantshare.ui.detail.PhotoDetailActivity;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.List;

/** Notifications received during the last 7 days; a tap opens the photo again. */
public class NotificationsActivity extends AppCompatActivity {

    private static final String TAG = "NotificationsActivity";

    private final AuthRepository authRepository = new AuthRepository();
    private final NotificationRepository notificationRepository = new NotificationRepository();

    private ProgressBar progress;
    private TextView emptyText;
    private NotificationAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        progress = findViewById(R.id.progress);
        emptyText = findViewById(R.id.empty_text);

        adapter = new NotificationAdapter(notification ->
                PhotoDetailActivity.start(this, notification.photoId));
        RecyclerView list = findViewById(R.id.notification_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        String uid = authRepository.getUid();
        if (uid == null || !authRepository.isRegistered()) {
            finish();
            return;
        }
        progress.setVisibility(View.VISIBLE);
        notificationRepository.getRecent(uid, new Callback<List<AppNotification>>() {
            @Override
            public void onSuccess(List<AppNotification> notifications) {
                if (isFinishing()) return;
                progress.setVisibility(View.GONE);
                adapter.submit(notifications);
                emptyText.setVisibility(notifications.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing()) return;
                Log.e(TAG, "Notifications loading failed", e);
                progress.setVisibility(View.GONE);
                emptyText.setText(R.string.notifications_error);
                emptyText.setVisibility(View.VISIBLE);
            }
        });
    }
}
