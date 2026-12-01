package com.example.plantshare.ui.profile;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.ExportRepository;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.auth.LoginActivity;
import com.example.plantshare.ui.auth.RegisterActivity;
import com.example.plantshare.ui.notifications.NotificationsActivity;
import com.example.plantshare.util.TurtleExporter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Profile tab. Anonymous visitor: invitation to log in or register.
 * Registered user: name, e-mail, recent notifications, RDF export (save or share) and logout button.
 */
public class ProfileFragment extends Fragment {

    private static final String TAG = "ProfileFragment";
    private static final String EXPORT_FILE = "plantshare_observations.ttl";

    private final AuthRepository authRepository = new AuthRepository();
    private final ExportRepository exportRepository = new ExportRepository();

    private TextView nameText;
    private TextView detailText;
    private View anonymousActions;
    private View registeredActions;
    private View exportButton;

    /** Turtle content waiting for the user to choose where to save it. */
    @Nullable private String pendingTurtle;

    /** System "save as" screen: the user picks the folder (e.g. Downloads) and the file name. */
    private final ActivityResultLauncher<String> saveFileLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/turtle"), uri -> {
                if (uri != null && pendingTurtle != null) saveToUri(uri, pendingTurtle);
                pendingTurtle = null;
            });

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
        exportButton = view.findViewById(R.id.export_rdf_button);
        exportButton.setOnClickListener(v -> exportRdf());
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

    /** Exports the user's photos as a Turtle file (SOSA + GeoSPARQL) and opens the share sheet. */
    private void exportRdf() {
        String uid = authRepository.getUid();
        if (uid == null) return;
        exportButton.setEnabled(false);
        exportRepository.getPhotosOf(uid, new Callback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) return;
                exportButton.setEnabled(true);
                if (photos.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.export_rdf_empty, Toast.LENGTH_LONG).show();
                    return;
                }
                chooseExportAction(TurtleExporter.export(photos));
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                exportButton.setEnabled(true);
                onExportError(e);
            }
        });
    }

    /** Lets the user save the file on the device or send it to another app. */
    private void chooseExportAction(String turtle) {
        String[] actions = {
                getString(R.string.export_rdf_save),
                getString(R.string.export_rdf_share)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.export_rdf_title)
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        pendingTurtle = turtle;
                        saveFileLauncher.launch(EXPORT_FILE);
                    } else {
                        try {
                            shareFile(writeExportFile(turtle));
                        } catch (IOException e) {
                            onExportError(e);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void saveToUri(Uri uri, String turtle) {
        try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("Cannot open " + uri);
            out.write(turtle.getBytes(StandardCharsets.UTF_8));
            Toast.makeText(requireContext(), R.string.export_rdf_saved, Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            onExportError(e);
        }
    }

    private File writeExportFile(String turtle) throws IOException {
        File directory = new File(requireContext().getCacheDir(), "exports");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Cannot create " + directory);
        File file = new File(directory, EXPORT_FILE);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(turtle.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    private void shareFile(File file) {
        Uri uri = FileProvider.getUriForFile(requireContext(),
                requireContext().getPackageName() + ".fileprovider", file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/turtle")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.export_rdf_subject))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, getString(R.string.export_rdf_title)));
    }

    private void onExportError(Exception e) {
        Log.e(TAG, "RDF export failed", e);
        Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_LONG).show();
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