package com.example.plantshare.data;

import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.plantshare.BuildConfig;
import com.example.plantshare.api.ApiClient;
import com.example.plantshare.api.dto.GbifOccurrenceCount;
import com.example.plantshare.api.dto.GbifSpecies;
import com.example.plantshare.api.dto.GbifVernacularNames;
import com.example.plantshare.api.dto.PlantNetResponse;
import com.example.plantshare.model.GbifInfo;
import com.example.plantshare.model.SpeciesSuggestion;

import java.util.ArrayList;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Response;

/**
 * Plant identification with Pl@ntNet and species information from GBIF.
 * Retrofit delivers the callbacks on the main thread.
 */
public class SpeciesRepository {

    private static final String TAG = "SpeciesRepository";
    private static final int MAX_SUGGESTIONS = 3;
    private static final String LANGUAGE = "fr";
    /** Lets Pl@ntNet detect the organ (leaf, flower, fruit, bark...). */
    private static final String ORGAN_AUTO = "auto";
    private static final String GBIF_FRENCH = "fra";
    private static final String COUNTRY_FRANCE = "FR";

    /** Thrown when Pl@ntNet does not recognise any plant on the image. */
    public static class NoSpeciesFoundException extends Exception {
        public NoSpeciesFoundException() {
            super("No species found");
        }
    }

    /** Thrown when the daily Pl@ntNet quota is reached. */
    public static class QuotaExceededException extends Exception {
        public QuotaExceededException() {
            super("Pl@ntNet quota exceeded");
        }
    }

    public boolean isPlantNetConfigured() {
        return !TextUtils.isEmpty(BuildConfig.PLANTNET_API_KEY);
    }

    /** Sends one JPEG image to Pl@ntNet and returns the best species, highest score first. */
    public void identify(byte[] jpeg, Callback<List<SpeciesSuggestion>> callback) {
        MultipartBody.Part image = MultipartBody.Part.createFormData(
                "images", "plant.jpg", RequestBody.create(jpeg, MediaType.get("image/jpeg")));
        RequestBody organs = RequestBody.create(ORGAN_AUTO, MediaType.get("text/plain"));

        ApiClient.plantNet()
                .identify(BuildConfig.PLANTNET_API_KEY, LANGUAGE, MAX_SUGGESTIONS, image, organs)
                .enqueue(new retrofit2.Callback<PlantNetResponse>() {
                    @Override
                    public void onResponse(@NonNull Call<PlantNetResponse> call,
                                           @NonNull Response<PlantNetResponse> response) {
                        if (response.code() == 404) {
                            callback.onError(new NoSpeciesFoundException());
                        } else if (response.code() == 429) {
                            callback.onError(new QuotaExceededException());
                        } else if (!response.isSuccessful() || response.body() == null) {
                            callback.onError(new IllegalStateException("Pl@ntNet HTTP " + response.code()));
                        } else {
                            List<SpeciesSuggestion> suggestions = toSuggestions(response.body());
                            if (suggestions.isEmpty()) {
                                callback.onError(new NoSpeciesFoundException());
                            } else {
                                callback.onSuccess(suggestions);
                            }
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<PlantNetResponse> call, @NonNull Throwable t) {
                        callback.onError(new Exception(t));
                    }
                });
    }

    /**
     * Loads taxonomy, French names and the number of observations in France.
     * Only the first call is required; the other two complete the result when they succeed.
     */
    public void getGbifInfo(long speciesKey, Callback<GbifInfo> callback) {
        GbifInfo info = new GbifInfo();
        info.speciesKey = speciesKey;

        ApiClient.gbif().getSpecies(speciesKey).enqueue(new retrofit2.Callback<GbifSpecies>() {
            @Override
            public void onResponse(@NonNull Call<GbifSpecies> call, @NonNull Response<GbifSpecies> response) {
                GbifSpecies species = response.body();
                if (!response.isSuccessful() || species == null) {
                    callback.onError(new IllegalStateException("GBIF HTTP " + response.code()));
                    return;
                }
                info.kingdom = species.kingdom;
                info.order = species.order;
                info.family = species.family;
                loadFrenchNames(info, callback);
            }

            @Override
            public void onFailure(@NonNull Call<GbifSpecies> call, @NonNull Throwable t) {
                callback.onError(new Exception(t));
            }
        });
    }

    private void loadFrenchNames(GbifInfo info, Callback<GbifInfo> callback) {
        ApiClient.gbif().getVernacularNames(info.speciesKey)
                .enqueue(new retrofit2.Callback<GbifVernacularNames>() {
                    @Override
                    public void onResponse(@NonNull Call<GbifVernacularNames> call,
                                           @NonNull Response<GbifVernacularNames> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            info.frenchName = firstFrenchName(response.body());
                        }
                        loadOccurrenceCount(info, callback);
                    }

                    @Override
                    public void onFailure(@NonNull Call<GbifVernacularNames> call, @NonNull Throwable t) {
                        Log.w(TAG, "GBIF vernacular names failed", t);
                        loadOccurrenceCount(info, callback);
                    }
                });
    }

    private void loadOccurrenceCount(GbifInfo info, Callback<GbifInfo> callback) {
        ApiClient.gbif().countOccurrences(info.speciesKey, COUNTRY_FRANCE, 0)
                .enqueue(new retrofit2.Callback<GbifOccurrenceCount>() {
                    @Override
                    public void onResponse(@NonNull Call<GbifOccurrenceCount> call,
                                           @NonNull Response<GbifOccurrenceCount> response) {
                        if (response.isSuccessful() && response.body() != null) {
                            info.occurrencesInFrance = response.body().count;
                        }
                        callback.onSuccess(info);
                    }

                    @Override
                    public void onFailure(@NonNull Call<GbifOccurrenceCount> call, @NonNull Throwable t) {
                        Log.w(TAG, "GBIF occurrence count failed", t);
                        callback.onSuccess(info);
                    }
                });
    }

    private static List<SpeciesSuggestion> toSuggestions(PlantNetResponse body) {
        List<SpeciesSuggestion> suggestions = new ArrayList<>();
        if (body.results == null) return suggestions;

        for (PlantNetResponse.Result result : body.results) {
            if (result.species == null || TextUtils.isEmpty(result.species.scientificNameWithoutAuthor)) {
                continue;
            }
            String commonName = result.species.commonNames != null && !result.species.commonNames.isEmpty()
                    ? result.species.commonNames.get(0)
                    : null;
            String family = result.species.family != null
                    ? result.species.family.scientificNameWithoutAuthor
                    : null;
            suggestions.add(new SpeciesSuggestion(result.species.scientificNameWithoutAuthor,
                    commonName, family, result.score, parseKey(result.gbif)));
            if (suggestions.size() == MAX_SUGGESTIONS) break;
        }
        return suggestions;
    }

    private static long parseKey(@Nullable PlantNetResponse.ExternalId gbif) {
        if (gbif == null || TextUtils.isEmpty(gbif.id)) return 0;
        try {
            return Long.parseLong(gbif.id);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Nullable
    private static String firstFrenchName(GbifVernacularNames names) {
        if (names.results == null) return null;
        for (GbifVernacularNames.Item item : names.results) {
            if (GBIF_FRENCH.equals(item.language) && !TextUtils.isEmpty(item.vernacularName)) {
                return item.vernacularName;
            }
        }
        return null;
    }
}
