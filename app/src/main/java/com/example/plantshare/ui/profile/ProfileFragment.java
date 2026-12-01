package com.example.plantshare.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.ui.auth.LoginActivity;
import com.example.plantshare.ui.auth.RegisterActivity;
import com.example.plantshare.ui.notifications.NotificationsActivity;
import com.google.firebase.auth.FirebaseUser;

/**
 * Profile tab. Anonymous visitor: invitation to log in or register.
 * Registered user: name, e-mail, recent notifications and logout button.
 */
public class ProfileFragment extends Fragment {

    private final AuthRepository authRepository = new AuthRepository();

    private TextView nameText;
    private TextView detailText;
    private View anonymousActions;
    private View registeredActions;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        nameText = view.findViewById(R.id.profile_name);
        detailText = view.findViewById(R.id.profile_detail);
        anonymousActions = view.findViewById(R.id.anonymous_actions);
        registeredActions = view.findViewById(R.id.registered_actions);

        view.findViewById(R.id.login_button).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));
        view.findViewById(R.id.register_button).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), RegisterActivity.class)));
        view.findViewById(R.id.notifications_button).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), NotificationsActivity.class)));
        view.findViewById(R.id.logout_button).setOnClickListener(v -> logout());
    }

    @Override
    public void onResume() {
        super.onResume();
        // Refresh each time we come back (e.g. after login or registration).
        updateUi();
    }

    private void updateUi() {
        if (authRepository.isRegistered()) {
            FirebaseUser user = authRepository.getCurrentUser();
            nameText.setText(authRepository.getDisplayName());
            detailText.setText(user != null ? user.getEmail() : "");
            anonymousActions.setVisibility(View.GONE);
            registeredActions.setVisibility(View.VISIBLE);
        } else {
            nameText.setText(R.string.profile_anonymous_title);
            detailText.setText(R.string.profile_anonymous_text);
            anonymousActions.setVisibility(View.VISIBLE);
            registeredActions.setVisibility(View.GONE);
        }
    }

    private void logout() {
        authRepository.logout(new Callback<FirebaseUser>() {
            @Override
            public void onSuccess(FirebaseUser user) {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), R.string.logout_success, Toast.LENGTH_SHORT).show();
                updateUi();
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                updateUi();
            }
        });
    }
}