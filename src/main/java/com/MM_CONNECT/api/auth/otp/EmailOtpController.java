package com.MM_CONNECT.api.auth.otp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth/email-otp")
@ConditionalOnProperty(name = "auth.email-otp.enabled", havingValue = "true")
public class EmailOtpController {
    private final EmailOtpService service;

    public EmailOtpController(EmailOtpService service) {
        this.service = service;
    }

    @PostMapping("/start")
    public ResponseEntity<EmailOtpService.Challenge> start(@Valid @RequestBody StartRequest request, HttpServletRequest http) {
        var challenge = service.start(request.email(), http.getRemoteAddr());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(challenge);
    }

    @PostMapping("/verify")
    public ResponseEntity<VerifyResponse> verify(@Valid @RequestBody VerifyRequest request) {
        String token = service.verify(request.email(), request.challengeId(), request.code());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new VerifyResponse(token));
    }

    public record StartRequest(@NotBlank @Email @Size(max = 100) String email) {}
    public record VerifyRequest(@NotBlank @Email @Size(max = 100) String email, @NotNull UUID challengeId,
                                @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    public record VerifyResponse(String firebaseCustomToken) {}
}
