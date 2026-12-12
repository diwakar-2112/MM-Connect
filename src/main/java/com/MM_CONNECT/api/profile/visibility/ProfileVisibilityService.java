package com.MM_CONNECT.api.profile.visibility;

import com.MM_CONNECT.api.admin.StaffAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class ProfileVisibilityService {
    private final ProfileVisibilityRepository repository;
    private final StaffAccessService staffAccess;
    private final Clock clock;

    public ProfileVisibilityService(ProfileVisibilityRepository repository, StaffAccessService staffAccess, Clock clock) {
        this.repository = repository;
        this.staffAccess = staffAccess;
        this.clock = clock;
    }

    public record Settings(long version, Map<String, Boolean> visibility) {}
    public record UpdateRequest(JsonNode expectedVersion, Map<String, JsonNode> visibility) {}

    @Transactional(readOnly = true)
    public Map<String, Boolean> readForMember() {
        return currentPolicy().effectiveVisibility();
    }

    @Transactional(readOnly = true)
    public Settings getSettings(UUID actorId) {
        staffAccess.requireSuperadmin(actorId);
        return settings(currentPolicy());
    }

    @Transactional
    public Settings updateSettings(UUID actorId, UpdateRequest request) {
        staffAccess.requireSuperadmin(actorId);
        JsonNode version = request.expectedVersion();
        if (version == null || !version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw badRequest("expectedVersion must be a non-negative integer.");
        }
        if (request.visibility() == null || request.visibility().isEmpty()) {
            throw badRequest("Provide at least one visibility change.");
        }

        Map<String, Boolean> changes = new LinkedHashMap<>();
        request.visibility().forEach((field, value) -> {
            if (!ProfileVisibilityField.defaults().containsKey(field)) {
                throw badRequest("The request contains an unsupported profile field.");
            }
            if (value == null || !value.isBoolean()) {
                throw badRequest("Visibility changes must be true or false.");
            }
            changes.put(field, value.booleanValue());
        });

        var policy = repository.findForUpdate().orElseThrow(ProfileVisibilityService::missingPolicy);
        if (policy.version() != version.longValue()) {
            var conflict = new ResponseStatusException(HttpStatus.CONFLICT, "Profile visibility changed. Reload and try again.");
            conflict.getBody().setProperty("code", "PROFILE_VISIBILITY_CONFLICT");
            throw conflict;
        }
        var effective = policy.effectiveVisibility();
        changes.entrySet().removeIf(change -> change.getValue().equals(effective.get(change.getKey())));
        if (!changes.isEmpty()) {
            policy.update(changes, clock.instant(), actorId);
        }
        return settings(policy);
    }

    private ProfileVisibilityPolicy currentPolicy() {
        return repository.findById((short) 1).orElseThrow(ProfileVisibilityService::missingPolicy);
    }

    private Settings settings(ProfileVisibilityPolicy policy) {
        return new Settings(policy.version(), policy.effectiveVisibility());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static IllegalStateException missingPolicy() {
        return new IllegalStateException("Profile visibility policy row is missing.");
    }
}
