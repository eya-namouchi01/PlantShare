package com.example.plantshare.api;

import com.example.plantshare.api.dto.GbifOccurrenceCount;
import com.example.plantshare.api.dto.GbifSpecies;
import com.example.plantshare.api.dto.GbifVernacularNames;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** GBIF public API (https://api.gbif.org), no key required. */
public interface GbifService {

    @GET("v1/species/{key}")
    Call<GbifSpecies> getSpecies(@Path("key") long speciesKey);

    @GET("v1/species/{key}/vernacularNames")
    Call<GbifVernacularNames> getVernacularNames(@Path("key") long speciesKey);

    /** With limit=0, only the number of recorded observations is returned. */
    @GET("v1/occurrence/search")
    Call<GbifOccurrenceCount> countOccurrences(
            @Query("taxonKey") long speciesKey,
            @Query("country") String countryCode,
            @Query("limit") int limit);
}
