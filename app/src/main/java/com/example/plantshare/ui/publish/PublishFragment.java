package com.example.plantshare.ui.publish;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.ui.auth.LoginActivity;
import com.google.android.material.button.MaterialButton;

/**
 * Publish tab. Registered user: button opening the publication form.
 * Anonymous visitor: invitation to log in first.
 */
public class PublishFragment extends Fragment {

    private final AuthRepository authRepository = new AuthRepository();

    private TextView messageText;
    private MaterialButton actionButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_publish, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        messageText = view.findViewById(R.id.publish_message);
        actionButton = view.findViewById(R.id.publish_action_button);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (authRepository.isRegistered()) {
            messageText.setText(R.string.publish_intro);
            actionButton.setText(R.string.publish_new);
            actionButton.setOnClickListener(v ->
                    startActivity(new Intent(requireContext(), PublishActivity.class)));
        } else {
            messageText.setText(R.string.publish_login_required);
            actionButton.setText(R.string.action_login);
            actionButton.setOnClickListener(v ->
                    startActivity(new Intent(requireContext(), LoginActivity.class)));
        }
    }
}
