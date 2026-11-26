package com.example.plantshare.ui.auth;

import android.content.Context;

import com.example.plantshare.R;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;

/** Turns Firebase Auth exceptions into messages the user can understand. */
public final class AuthErrors {

    private AuthErrors() {
    }

    public static String toMessage(Context context, Exception e) {
        if (e instanceof FirebaseNetworkException) {
            return context.getString(R.string.error_network);
        }
        if (e instanceof FirebaseTooManyRequestsException) {
            return context.getString(R.string.error_too_many_requests);
        }
        if (e instanceof FirebaseAuthWeakPasswordException) {
            return context.getString(R.string.error_weak_password);
        }
        if (e instanceof FirebaseAuthUserCollisionException) {
            return context.getString(R.string.error_email_in_use);
        }
        if (e instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) e).getErrorCode();
            switch (code) {
                case "ERROR_INVALID_EMAIL":
                    return context.getString(R.string.error_invalid_email);
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_USER_NOT_FOUND":
                case "ERROR_INVALID_CREDENTIAL":
                    return context.getString(R.string.error_wrong_credentials);
                default:
                    break;
            }
        }
        return context.getString(R.string.error_generic);
    }
}
