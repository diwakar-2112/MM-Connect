package com.MM_CONNECT.api.profile.visibility;

import com.MM_CONNECT.api.admin.StaffAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileVisibilityServiceTests {
    private final ProfileVisibilityRepository repository = mock(ProfileVisibilityRepository.class);
    private final StaffAccessService staff = mock(StaffAccessService.class);
    private final ProfileVisibilityPolicy policy = new ProfileVisibilityPolicy();
    private final ProfileVisibilityService service = new ProfileVisibilityService(repository, staff, Clock.systemUTC());
    private final UUID actor = UUID.randomUUID();
    private final JsonMapper json = new JsonMapper();

    @BeforeEach
    void setUp() {
        when(repository.findById((short) 1)).thenReturn(Optional.of(policy));
        when(repository.findForUpdate()).thenReturn(Optional.of(policy));
    }

    @Test
    void patchPreservesOtherFieldsAndRejectsStaleChanges() {
        var defaults = service.getSettings(actor);
        assertEquals(0, defaults.version());
        assertFalse(defaults.visibility().get("schoolScores"));
        assertTrue(defaults.visibility().get("institutionNames"));

        var updated = service.updateSettings(actor, request("""
                {"expectedVersion":0,"visibility":{"institutionNames":false,"workCity":false}}
                """));
        assertEquals(1, updated.version());
        assertFalse(updated.visibility().get("institutionNames"));
        assertFalse(updated.visibility().get("workCity"));
        assertTrue(updated.visibility().get("currentCity"));
        assertEquals(updated.visibility(), service.readForMember());
        verify(staff, times(2)).requireSuperadmin(actor);

        var conflict = assertThrows(ResponseStatusException.class, () -> service.updateSettings(actor, request("""
                {"expectedVersion":0,"visibility":{"institutionNames":true}}
                """)));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("PROFILE_VISIBILITY_CONFLICT", conflict.getBody().getProperties().get("code"));

        var same = service.updateSettings(actor, request("""
                {"expectedVersion":1,"visibility":{"workCity":false}}
                """));
        assertEquals(updated, same);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"expectedVersion\":0,\"visibility\":{\"phoneNumber\":true}}",
            "{\"expectedVersion\":0,\"visibility\":{\"workCity\":\"false\"}}",
            "{\"expectedVersion\":0,\"visibility\":{\"workCity\":null}}",
            "{\"expectedVersion\":0,\"visibility\":{}}",
            "{\"expectedVersion\":\"0\",\"visibility\":{\"workCity\":false}}",
            "{\"expectedVersion\":-1,\"visibility\":{\"workCity\":false}}"
    })
    void malformedPatchesNeverLockOrChangeThePolicy(String body) {
        var error = assertThrows(ResponseStatusException.class, () -> service.updateSettings(actor, request(body)));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(repository);
        assertEquals(0, policy.version());
    }

    private ProfileVisibilityService.UpdateRequest request(String body) {
        return json.readValue(body, ProfileVisibilityService.UpdateRequest.class);
    }
}
