package com.MM_CONNECT.api.profile.visibility;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/admin/permissions/profile-visibility")
public class ProfileVisibilityController {
    private final ProfileVisibilityService service;

    public ProfileVisibilityController(ProfileVisibilityService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ProfileVisibilityService.Settings> get(@AuthenticationPrincipal UUID actorId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.getSettings(actorId));
    }

    @PatchMapping
    public ResponseEntity<ProfileVisibilityService.Settings> update(@AuthenticationPrincipal UUID actorId,
            @RequestBody ProfileVisibilityService.UpdateRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.updateSettings(actorId, request));
    }
}
