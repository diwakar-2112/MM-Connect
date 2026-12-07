package com.MM_CONNECT.api.config.version;

import com.MM_CONNECT.api.config.version.AppVersionDtos.AdminPolicy;
import com.MM_CONNECT.api.config.version.AppVersionDtos.PublicPolicy;
import com.MM_CONNECT.api.config.version.AppVersionDtos.PublishRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

@RestController
public class AppVersionController {
    private final AppVersionService versions;

    public AppVersionController(AppVersionService versions) {
        this.versions = versions;
    }

    @GetMapping("/v1/app-version")
    public ResponseEntity<PublicPolicy> getPublicPolicy(@RequestParam(defaultValue = "") String platform) {
        return policyResponse(versions.getPublicPolicy(platform));
    }

    @GetMapping("/v1/admin/app-versions")
    public ResponseEntity<AdminPolicy> getAdminPolicy(@AuthenticationPrincipal UUID actorId,
                                                      @RequestParam(defaultValue = "") String platform) {
        return policyResponse(versions.getAdminPolicy(actorId, platform));
    }

    @PostMapping("/v1/admin/app-versions")
    public ResponseEntity<AdminPolicy> publish(@AuthenticationPrincipal UUID actorId,
                                               @Valid @RequestBody PublishRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(versions.publish(actorId, request));
    }

    private <T> ResponseEntity<T> policyResponse(Optional<T> policy) {
        return policy.map(value -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value))
                .orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
    }
}
