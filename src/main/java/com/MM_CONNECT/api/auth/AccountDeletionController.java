package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.auth.dto.SessionRequest;
import jakarta.validation.Valid;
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

    @PostMapping("/v1/account/deletion")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal UUID memberId,
                                               @Valid @RequestBody SessionRequest request) {
        service.requestDeletion(memberId, request.firebaseToken());
        return ResponseEntity.accepted().build();
    }
}
