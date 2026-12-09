package com.MM_CONNECT.api.config.version;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Each published revision is also its own audit record. */
@Entity
@Immutable
@Table(name = "app_version_policy_revisions")
public class AppVersionPolicy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 7)
    private Platform platform;

    @Column(name = "latest_version", nullable = false, length = 32)
    private String latestVersion;

    @Column(name = "latest_build", nullable = false)
    private int latestBuild;

    @Column(name = "minimum_supported_build", nullable = false)
    private int minimumSupportedBuild;

    @Column(name = "store_url", nullable = false, length = 1024)
    private String storeUrl;

    @Column(name = "update_message", length = 500)
    private String updateMessage;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_user_id", nullable = false)
    private UUID updatedByUserId;

    @Column(name = "updated_by", nullable = false, length = 64)
    private String updatedBy;

    protected AppVersionPolicy() {}

    AppVersionPolicy(Platform platform, AppVersionDtos.PublishRequest request, UUID actorId, String username,
                     Instant updatedAt) {
        this.platform = platform;
        this.latestVersion = request.latestVersion();
        this.latestBuild = request.latestBuild();
        this.minimumSupportedBuild = request.minimumSupportedBuild();
        this.storeUrl = request.storeUrl();
        this.updateMessage = request.updateMessage();
        this.updatedByUserId = actorId;
        this.updatedBy = username;
        this.updatedAt = updatedAt;
    }

    AppVersionDtos.PublicPolicy publicPolicy() {
        return new AppVersionDtos.PublicPolicy(platform.apiName(), latestVersion, latestBuild,
                minimumSupportedBuild, storeUrl, updateMessage);
    }

    AppVersionDtos.AdminPolicy adminPolicy() {
        return new AppVersionDtos.AdminPolicy(platform.apiName(), latestVersion, latestBuild,
                minimumSupportedBuild, storeUrl, updateMessage, updatedAt, updatedBy);
    }

    public enum Platform {
        ANDROID, IOS;

        String apiName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
