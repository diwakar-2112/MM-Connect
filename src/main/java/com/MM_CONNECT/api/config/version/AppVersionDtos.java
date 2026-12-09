package com.MM_CONNECT.api.config.version;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AppVersionDtos {
    private AppVersionDtos() {}

    public record PublishRequest(
            @NotBlank @Size(max = 7) String platform,
            @NotBlank @Pattern(regexp = "[0-9]+\\.[0-9]+\\.[0-9]+") @Size(max = 32) String latestVersion,
            @NotNull @Positive Integer latestBuild,
            @NotNull @Positive Integer minimumSupportedBuild,
            @NotBlank @Size(max = 1024) String storeUrl,
            @Size(max = 500) String updateMessage
    ) {
        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        public static PublishRequest fromJson(
                @JsonProperty("platform") String platform,
                @JsonProperty("latestVersion") String latestVersion,
                @JsonProperty("latestBuild") Object latestBuild,
                @JsonProperty("minimumSupportedBuild") Object minimumSupportedBuild,
                @JsonProperty("storeUrl") String storeUrl,
                @JsonProperty("updateMessage") String updateMessage) {
            return new PublishRequest(platform, latestVersion, readBuild(latestBuild),
                    readBuild(minimumSupportedBuild), storeUrl, updateMessage);
        }

        private static Integer readBuild(Object value) {
            if (value == null || value instanceof Integer) return (Integer) value;
            throw new IllegalArgumentException("Build numbers must be JSON integers.");
        }
    }

    public record PublicPolicy(String platform, String latestVersion, int latestBuild, int minimumSupportedBuild,
                               String storeUrl, String updateMessage) {}

    public record AdminPolicy(String platform, String latestVersion, int latestBuild, int minimumSupportedBuild,
                              String storeUrl, String updateMessage,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) Instant updatedAt, String updatedBy) {}
}
