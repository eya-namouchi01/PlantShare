package com.example.plantshare.api;

import com.example.plantshare.api.dto.PlantNetResponse;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;
import retrofit2.http.Query;

/** Pl@ntNet identification API (https://my.plantnet.org). */
public interface PlantNetService {

    /** Identifies the plant on one image, among all floras ("all" project). */
    @Multipart
    @POST("v2/identify/all")
    Call<PlantNetResponse> identify(
            @Query("api-key") String apiKey,
            @Query("lang") String language,
            @Query("nb-results") int maxResults,
            @Part MultipartBody.Part image,
            @Part("organs") RequestBody organs);
}
