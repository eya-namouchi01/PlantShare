package com.example.plantshare;

import android.app.Application;

import com.example.plantshare.data.AuthRepository;
import com.example.plantshare.notification.NotificationHelper;
import com.example.plantshare.notification.NotificationScheduler;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;

import java.io.File;

/** Application entry point: session, map and notification setup. */
public class PlantShareApp extends Application {

    private static final String MAP_USER_AGENT =
            "PlantShare/1.0 (student project, Universite de Montpellier; +https://github.com/eya-namouchi01/PlantShare)";

    @Override
    public void onCreate() {
        super.onCreate();
        // Every visitor gets a Firebase session (anonymous until they sign up).
        new AuthRepository().ensureSignedIn(null);
        configureMaps();
        NotificationHelper.createChannel(this);
        NotificationScheduler.schedulePeriodic(this);
    }

    /** osmdroid settings: identifiable user agent and tile cache in the app cache. */
    private void configureMaps() {
        IConfigurationProvider config = Configuration.getInstance();
        config.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
        config.setUserAgentValue(MAP_USER_AGENT);
        File basePath = new File(getCacheDir(), "osmdroid");
        config.setOsmdroidBasePath(basePath);
        config.setOsmdroidTileCache(new File(basePath, "tiles"));
    }
}
