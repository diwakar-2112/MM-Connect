package com.MM_CONNECT.api.push;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/push/devices")
@ConditionalOnProperty(prefix = "app.push-notifications", name = "enabled", havingValue = "true")
public class PushDeviceController {
    private final PushDeviceService devices;

    public PushDeviceController(PushDeviceService devices) {
        this.devices = devices;
    }

    @PutMapping
    public ResponseEntity<DeviceRegistration> register(@AuthenticationPrincipal UUID userId,
                                                        @Valid @RequestBody RegisterDevice request) {
        UUID deviceId = devices.register(userId, request.installationId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new DeviceRegistration(deviceId));
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Void> unregister(@AuthenticationPrincipal UUID userId, @PathVariable UUID deviceId) {
        devices.unregister(userId, deviceId);
        return ResponseEntity.noContent().build();
    }

    public record RegisterDevice(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,128}") String installationId) {}

    public record DeviceRegistration(UUID deviceId) {}
}
