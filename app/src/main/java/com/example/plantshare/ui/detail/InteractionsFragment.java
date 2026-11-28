package com.example.plantshare.ui.detail;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.plantshare.R;
import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.data.Callback;
import com.example.plantshare.data.FirestoreContract;
import com.example.plantshare.data.InteractionRepository;
import com.example.plantshare.data.PhotoRepository;
import com.example.plantshare.model.Comment;
import com.example.plantshare.model.Photo;
import com.example.plantshare.ui.auth.LoginActivity;
import com.example.plantshare.util.DateUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

/**
 * Like / unlike, report and comments of one photo.
 * Likes and reports are open to anonymous visitors; commenting requires an account.
 */
public class InteractionsFragment extends Fragment {

    private static final String TAG = "InteractionsFragment";
    private static final String ARG_PHOTO_ID = "photo_id";
    private static final int MAX_COMMENT_LENGTH = 500;

    /** Report reason codes, in the same order as R.array.report_reasons. */
    private static final String[] REPORT_REASON_CODES = {
            FirestoreContract.REASON_INAPPROPRIATE,
            FirestoreContract.REASON_WRONG_IDENTIFICATION,
            FirestoreContract.REASON_WRONG_LOCATION,
            FirestoreContract.REASON_SPAM,
            FirestoreContract.REASON_OTHER
    };

    private final AuthRepository authRepository = new AuthRepository();
    private final InteractionRepository interactionRepository = new InteractionRepository();
    private final PhotoRepository photoRepository = new PhotoRepository();

    private String photoId;
    private boolean liked;
    private boolean reported;

    private MaterialButton likeButton;
    private MaterialButton reportButton;
    private TextView commentsTitle;
    private TextView noCommentsText;
    private LinearLayout commentsContainer;
    private View commentInputGroup;
    private TextInputEditText commentInput;
    private MaterialButton sendButton;
    private View loginPromptGroup;

    @Nullable private ListenerRegistration photoListener;
    @Nullable private ListenerRegistration commentsListener;

    public static InteractionsFragment newInstance(String photoId) {
        InteractionsFragment fragment = new InteractionsFragment();
        Bundle args = new Bundle();
        args.putString(ARG_PHOTO_ID, photoId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_interactions, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        photoId = requireArguments().getString(ARG_PHOTO_ID);

        likeButton = view.findViewById(R.id.like_button);
        reportButton = view.findViewById(R.id.report_button);
        commentsTitle = view.findViewById(R.id.comments_title);
        noCommentsText = view.findViewById(R.id.no_comments_text);
        commentsContainer = view.findViewById(R.id.comments_container);
        commentInputGroup = view.findViewById(R.id.comment_input_group);
        commentInput = view.findViewById(R.id.comment_input);
        sendButton = view.findViewById(R.id.send_button);
        loginPromptGroup = view.findViewById(R.id.login_prompt_group);

        likeButton.setOnClickListener(v -> toggleLike());
        reportButton.setOnClickListener(v -> showReportDialog());
        sendButton.setOnClickListener(v -> sendComment());
        view.findViewById(R.id.login_to_comment_button).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));

        updateLikeButton();
        updateReportButton();
    }

    @Override
    public void onStart() {
        super.onStart();
        photoListener = photoRepository.listenPhoto(photoId, new Callback<Photo>() {
            @Override
            public void onSuccess(Photo photo) {
                if (!isAdded()) return;
                likeButton.setText(String.valueOf(photo.likeCount));
                commentsTitle.setText(getString(R.string.comments_title, photo.commentCount));
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Photo listener failed", e);
            }
        });
        commentsListener = interactionRepository.listenComments(photoId, new Callback<List<Comment>>() {
            @Override
            public void onSuccess(List<Comment> comments) {
                if (isAdded()) showComments(comments);
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Comments listener failed", e);
            }
        });
        loadLikeState();
        loadReportState();
    }

    @Override
    public void onResume() {
        super.onResume();
        // The user may come back from the login screen.
        boolean registered = authRepository.isRegistered();
        commentInputGroup.setVisibility(registered ? View.VISIBLE : View.GONE);
        loginPromptGroup.setVisibility(registered ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onStop() {
        super.onStop();
        if (photoListener != null) photoListener.remove();
        if (commentsListener != null) commentsListener.remove();
        photoListener = null;
        commentsListener = null;
    }

    // ---------------------------------------------------------------- likes

    private void loadLikeState() {
        interactionRepository.isLiked(photoId, new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean isLiked) {
                if (!isAdded()) return;
                liked = isLiked;
                updateLikeButton();
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Like state loading failed", e);
            }
        });
    }

    private void toggleLike() {
        likeButton.setEnabled(false);
        interactionRepository.toggleLike(photoId, new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean nowLiked) {
                if (!isAdded()) return;
                liked = nowLiked;
                updateLikeButton();
                likeButton.setEnabled(true);
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                Log.e(TAG, "Like failed", e);
                likeButton.setEnabled(true);
                Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateLikeButton() {
        likeButton.setIconResource(liked ? R.drawable.ic_heart_filled : R.drawable.ic_heart);
        likeButton.setIconTintResource(liked ? R.color.like_red : R.color.neutral_600);
        likeButton.setContentDescription(getString(liked ? R.string.action_unlike : R.string.action_like));
    }

    // -------------------------------------------------------------- reports

    private void loadReportState() {
        interactionRepository.isReported(photoId, new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean isReported) {
                if (!isAdded()) return;
                reported = isReported;
                updateReportButton();
            }

            @Override
            public void onError(Exception e) {
                Log.w(TAG, "Report state loading failed", e);
            }
        });
    }

    /** Once reported, the button shows "Signalée" and can no longer be used. */
    private void updateReportButton() {
        reportButton.setText(reported ? R.string.report_done : R.string.action_report);
        reportButton.setEnabled(!reported);
    }

    private void showReportDialog() {
        if (reported) return;
        final int[] selected = {-1};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.report_title)
                .setSingleChoiceItems(R.array.report_reasons, -1, (dialog, which) -> selected[0] = which)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_report, (dialog, which) -> {
                    if (selected[0] >= 0) sendReport(REPORT_REASON_CODES[selected[0]]);
                })
                .show();
    }

    private void sendReport(String reasonCode) {
        interactionRepository.report(photoId, reasonCode, new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean isNewReport) {
                if (!isAdded()) return;
                reported = true;
                updateReportButton();
                Toast.makeText(requireContext(),
                        isNewReport ? R.string.report_sent : R.string.report_already_sent,
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                Log.e(TAG, "Report failed", e);
                Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ------------------------------------------------------------- comments

    private void showComments(List<Comment> comments) {
        commentsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        String currentUid = authRepository.getUid();
        for (Comment comment : comments) {
            View item = inflater.inflate(R.layout.item_comment, commentsContainer, false);
            boolean isMine = currentUid != null && currentUid.equals(comment.authorId);
            ((TextView) item.findViewById(R.id.comment_author))
                    .setText(isMine ? getString(R.string.comment_author_you) : comment.authorName);
            ((TextView) item.findViewById(R.id.comment_date)).setText(comment.createdAt != null
                    ? DateUtils.formatDate(comment.createdAt.toDate())
                    : getString(R.string.comment_just_now));
            ((TextView) item.findViewById(R.id.comment_text)).setText(comment.text);
            commentsContainer.addView(item);
        }
        noCommentsText.setVisibility(comments.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void sendComment() {
        String text = commentInput.getText() == null ? "" : commentInput.getText().toString().trim();
        if (TextUtils.isEmpty(text)) return;
        if (text.length() > MAX_COMMENT_LENGTH) {
            Toast.makeText(requireContext(), R.string.comment_too_long, Toast.LENGTH_SHORT).show();
            return;
        }

        sendButton.setEnabled(false);
        interactionRepository.addComment(photoId, authRepository.getDisplayName(), text,
                new Callback<Void>() {
                    @Override
                    public void onSuccess(Void unused) {
                        if (!isAdded()) return;
                        sendButton.setEnabled(true);
                        commentInput.setText("");
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded()) return;
                        Log.e(TAG, "Comment failed", e);
                        sendButton.setEnabled(true);
                        Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_SHORT).show();
                    }
                });
    }
}
