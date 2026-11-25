package com.example.plantshare;

import static org.junit.Assert.assertNotNull;

import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Instrumented test: checks that the app can reach Firebase.
 */
@RunWith(AndroidJUnit4.class)
public class FirebaseConnectivityTest {

    private static final String TAG = "FIREBASE_TEST";
    private static final long TIMEOUT_SECONDS = 30;

    @Test
    public void anonymousSignInAndFirestoreWrite() throws Exception {
        // Anonymous sign-in
        AuthResult result = Tasks.await(
                FirebaseAuth.getInstance().signInAnonymously(),
                TIMEOUT_SECONDS, TimeUnit.SECONDS);
        String uid = result.getUser().getUid();
        assertNotNull("Anonymous sign-in returned no uid", uid);
        Log.d(TAG, "1/2 Anonymous sign-in OK, uid = " + uid);

        // Firestore write
        Map<String, Object> data = new HashMap<>();
        data.put("message", "connection OK");
        data.put("uid", uid);
        data.put("createdAt", FieldValue.serverTimestamp());

        DocumentReference ref = Tasks.await(
                FirebaseFirestore.getInstance().collection("test").add(data),
                TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull("Firestore write returned no document id", ref.getId());
        Log.d(TAG, "2/2 Firestore write OK, document = " + ref.getId());

        // Clean up: delete the test document so the database stays clean
        Tasks.await(ref.delete(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}