package com.MM_CONNECT.api.config.version;

import com.MM_CONNECT.api.admin.StaffAccessService;
import com.MM_CONNECT.api.admin.auth.StaffAccountRepository;
import com.MM_CONNECT.api.config.version.AppVersionDtos.AdminPolicy;
import com.MM_CONNECT.api.config.version.AppVersionDtos.PublicPolicy;
import com.MM_CONNECT.api.config.version.AppVersionDtos.PublishRequest;
import com.MM_CONNECT.api.config.version.AppVersionPolicy.Platform;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Clock;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AppVersionService {
    private final AppVersionPolicyRepository policies;
    private final StaffAccountRepository staffAccounts;
    private final StaffAccessService staffAccess;
    private final Clock clock;

    public AppVersionService(AppVersionPolicyRepository policies, StaffAccountRepository staffAccounts,
                             StaffAccessService staffAccess, Clock clock) {
        this.policies = policies;
        this.staffAccounts = staffAccounts;
        this.staffAccess = staffAccess;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<PublicPolicy> getPublicPolicy(String platform) {
        return policies.findFirstByPlatformOrderByIdDesc(parsePlatform(platform)).map(AppVersionPolicy::publicPolicy);
    }

    @Transactional(readOnly = true)
    public Optional<AdminPolicy> getAdminPolicy(UUID actorId, String platform) {
        staffAccess.requireSuperadmin(actorId);
        return policies.findFirstByPlatformOrderByIdDesc(parsePlatform(platform)).map(AppVersionPolicy::adminPolicy);
    }

    @Transactional
    public AdminPolicy publish(UUID actorId, PublishRequest request) {
        staffAccess.requireSuperadmin(actorId);
        Platform platform = parsePlatform(request.platform());
        if (request.minimumSupportedBuild() > request.latestBuild()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "minimumSupportedBuild must be less than or equal to latestBuild.");
        }
        validateStoreUrl(platform, request.storeUrl());
        String username = staffAccounts.findById(actorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff permission required."))
                .getUsername();
        var revision = new AppVersionPolicy(platform, request, actorId, username, clock.instant());
        return policies.save(revision).adminPolicy();
    }

    private Platform parsePlatform(String value) {
        try {
            return Platform.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "platform must be android or ios.");
        }
    }

    private void validateStoreUrl(Platform platform, String storeUrl) {
        URI uri;
        try {
            uri = URI.create(storeUrl);
        } catch (IllegalArgumentException ex) {
            throw invalidStoreUrl();
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getPort() != -1 || uri.getFragment() != null) {
            throw invalidStoreUrl();
        }

        boolean listing = switch (platform) {
            case ANDROID -> "play.google.com".equalsIgnoreCase(uri.getHost())
                    && "/store/apps/details".equals(uri.getRawPath()) && hasPlayListingId(uri.getRawQuery());
            case IOS -> "apps.apple.com".equalsIgnoreCase(uri.getHost())
                    && uri.getRawPath().matches("/(?:[a-zA-Z]{2}/)?app/(?:[^/]+/)?id[0-9]+/?");
        };
        if (!listing) throw invalidStoreUrl();
    }

    private boolean hasPlayListingId(String query) {
        return query != null && Arrays.stream(query.split("&"))
                .anyMatch(part -> part.matches("id=[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+"));
    }

    private ResponseStatusException invalidStoreUrl() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "storeUrl must be an HTTPS app listing for the selected platform.");
    }
}
