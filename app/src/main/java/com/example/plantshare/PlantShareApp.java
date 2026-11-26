package com.example.plantshare;

import android.app.Application;

import com.example.plantshare.data.AuthRepository;

/**
 * Application entry point. Makes sure every visitor has a Firebase identity:
 * if nobody is signed in, an anonymous session is created so that likes and
 * reports can be attributed to a uid.
 */
public class PlantShareApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        new AuthRepository().ensureSignedIn(null);
    }
}
