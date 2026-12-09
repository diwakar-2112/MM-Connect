package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.auth.dto.SessionRequest;
import com.MM_CONNECT.api.auth.otp.EmailOtpService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AccountDeletionController {
    private final AccountDeletionService service;

    public AccountDeletionController(AccountDeletionService service) {
        this.service = service;
    }

    @PostMapping("/v1/account/deletion/otp/start")
    public ResponseEntity<EmailOtpService.Challenge> startEmailConfirmation(@AuthenticationPrincipal UUID memberId,
                                                                           HttpServletRequest http) {
        var challenge = service.startEmailConfirmation(memberId, http.getRemoteAddr());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(challenge);
    }

    @PostMapping("/v1/account/deletion/otp/verify")
    public ResponseEntity<Void> verifyEmailAndDelete(@AuthenticationPrincipal UUID memberId,
                                                    @Valid @RequestBody DeletionCode request) {
        service.verifyEmailAndDelete(memberId, request.challengeId(), request.code());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/v1/account/deletion")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal UUID memberId,
                                               @Valid @RequestBody SessionRequest request) {
        service.requestDeletion(memberId, request.firebaseToken());
        return ResponseEntity.accepted().build();
    }

    public record DeletionCode(@NotNull UUID challengeId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
}
