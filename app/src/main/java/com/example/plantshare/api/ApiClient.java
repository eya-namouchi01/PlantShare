package com.example.plantshare.api;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Creates the Retrofit clients once and shares them. */
public final class ApiClient {

    private static final String PLANTNET_BASE_URL = "https://my-api.plantnet.org/";
    private static final String GBIF_BASE_URL = "https://api.gbif.org/";

    private static PlantNetService plantNetService;
    private static GbifService gbifService;

    private ApiClient() {
    }

    public static synchronized PlantNetService plantNet() {
        if (plantNetService == null) {
            plantNetService = build(PLANTNET_BASE_URL).create(PlantNetService.class);
        }
        return plantNetService;
    }

    public static synchronized GbifService gbif() {
        if (gbifService == null) {
            gbifService = build(GBIF_BASE_URL).create(GbifService.class);
        }
        return gbifService;
    }

    private static Retrofit build(String baseUrl) {
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }
}
