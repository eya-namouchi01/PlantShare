package com.example.plantshare.util;

import androidx.annotation.Nullable;

import com.example.plantshare.model.Photo;
import com.google.firebase.Timestamp;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Converts photos into RDF (Turtle syntax) using the W3C SOSA ontology for observations
 * and OGC GeoSPARQL for locations.
 * Each photo becomes a sosa:Observation whose feature of interest is the plant,
 * itself a geo:Feature with a WKT point geometry.
 */
public final class TurtleExporter {

    /** Namespace of the PlantShare resources. */
    public static final String BASE = "http://example.org/plantshare/";

    private TurtleExporter() {
    }

    public static String export(List<Photo> photos) {
        StringBuilder ttl = new StringBuilder();
        ttl.append("@prefix sosa: <http://www.w3.org/ns/sosa/> .\n")
                .append("@prefix geo: <http://www.opengis.net/ont/geosparql#> .\n")
                .append("@prefix dcterms: <http://purl.org/dc/terms/> .\n")
                .append("@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n")
                .append("@prefix xsd: <http://www.w3.org/2001/XMLSchema#> .\n")
                .append("@prefix ps: <").append(BASE).append("> .\n\n");

        ttl.append("ps:species a sosa:ObservableProperty ;\n")
                .append("    rdfs:label \"Espèce de la plante\"@fr .\n\n")
                .append("ps:plantnetIdentification a sosa:Procedure ;\n")
                .append("    rdfs:label \"Identification automatique Pl@ntNet\"@fr ;\n")
                .append("    rdfs:seeAlso <https://my.plantnet.org/> .\n\n");

        for (Photo photo : photos) {
            appendPhoto(ttl, photo);
        }
        return ttl.toString();
    }

    private static void appendPhoto(StringBuilder ttl, Photo photo) {
        String id = photo.id;
        String observation = "ps:observation_" + id;
        String plant = "ps:plant_" + id;
        String geometry = "ps:geometry_" + id;

        // Observation
        ttl.append(observation).append(" a sosa:Observation ;\n")
                .append("    sosa:hasFeatureOfInterest ").append(plant).append(" ;\n")
                .append("    sosa:observedProperty ps:species ;\n");
        if (photo.hasSpecies()) {
            ttl.append("    sosa:usedProcedure ps:plantnetIdentification ;\n")
                    .append("    sosa:hasSimpleResult ").append(literal(photo.speciesScientificName)).append(" ;\n")
                    .append("    ps:identificationScore \"")
                    .append(String.format(Locale.ROOT, "%.4f", photo.identificationScore))
                    .append("\"^^xsd:decimal ;\n");
            if (photo.gbifKey > 0) {
                ttl.append("    rdfs:seeAlso <https://www.gbif.org/species/").append(photo.gbifKey).append("> ;\n");
            }
        }
        appendDate(ttl, "sosa:phenomenonTime", photo.takenAt);
        appendDate(ttl, "sosa:resultTime", photo.createdAt);
        appendText(ttl, "dcterms:creator", photo.authorName);
        appendText(ttl, "dcterms:description", photo.description);
        ttl.append("    ps:likeCount ").append(photo.likeCount).append(" ;\n")
                .append("    ps:commentCount ").append(photo.commentCount).append(" .\n\n");

        // Feature of interest: the observed plant and its place
        ttl.append(plant).append(" a sosa:FeatureOfInterest, geo:Feature ;\n");
        appendText(ttl, "rdfs:label", firstNonEmpty(photo.speciesCommonName, photo.speciesScientificName));
        appendText(ttl, "ps:placeName", photo.placeName);
        appendText(ttl, "ps:site", photo.site);
        appendText(ttl, "ps:howToGetThere", photo.howToGetThere);
        ttl.append("    geo:hasGeometry ").append(geometry).append(" .\n\n");

        // Geometry: WKT uses the "longitude latitude" order
        ttl.append(geometry).append(" a geo:Geometry ;\n")
                .append("    geo:asWKT \"POINT(")
                .append(String.format(Locale.ROOT, "%.6f %.6f", photo.longitude, photo.latitude))
                .append(")\"^^geo:wktLiteral ;\n")
                .append("    ps:preciseLocation ").append(photo.preciseLocation).append(" .\n\n");
    }

    private static void appendDate(StringBuilder ttl, String predicate, @Nullable Timestamp timestamp) {
        if (timestamp == null) return;
        ttl.append("    ").append(predicate).append(" \"").append(isoDate(timestamp.toDate()))
                .append("\"^^xsd:dateTime ;\n");
    }

    private static void appendText(StringBuilder ttl, String predicate, @Nullable String value) {
        if (value == null || value.trim().isEmpty()) return;
        ttl.append("    ").append(predicate).append(" ").append(literal(value)).append(" ;\n");
    }

    @Nullable
    private static String firstNonEmpty(@Nullable String first, @Nullable String second) {
        return first != null && !first.isEmpty() ? first : second;
    }

    private static String isoDate(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(date);
    }

    /** Turtle string literal with escaped quotes, backslashes and line breaks. */
    private static String literal(String value) {
        String escaped = value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
        return "\"" + escaped + "\"";
    }
}
