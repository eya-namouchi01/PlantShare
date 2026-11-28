package com.example.plantshare;

import android.app.Application;

import com.example.plantshare.data.AuthRepository;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;

import java.io.File;

/**
 * Application entry point.
 * - Makes sure every visitor has a Firebase identity: if nobody is signed in,
 *   an anonymous session is created so that likes and reports can be attributed to a uid.
 * - Configures the OpenStreetMap library (identification and tile cache in the app folder).
 */
public class PlantShareApp extends Application {

    /**
     * The OpenStreetMap tile usage policy requires a user agent that names the
     * application and gives a way to contact its author; generic ids are blocked.
     */
    private static final String MAP_USER_AGENT =
            "PlantShare/1.0 (student project, Universite de Montpellier; +https://github.com/eya-namouchi01/PlantShare)";

    @Override
    public void onCreate() {
        super.onCreate();
        new AuthRepository().ensureSignedIn(null);
        configureMaps();
    }

    private void configureMaps() {
        IConfigurationProvider config = Configuration.getInstance();
        config.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
        config.setUserAgentValue(MAP_USER_AGENT);
        File basePath = new File(getCacheDir(), "osmdroid");
        config.setOsmdroidBasePath(basePath);
        config.setOsmdroidTileCache(new File(basePath, "tiles"));
    }
}