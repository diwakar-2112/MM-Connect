package com.MM_CONNECT.api.profile.contact;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/profiles/me/contact-details")
public class ContactDetailsController {
    private final ContactDetailsService contacts;

    public ContactDetailsController(ContactDetailsService contacts) {
        this.contacts = contacts;
    }

    @GetMapping
    public ResponseEntity<ContactDetails> read(@AuthenticationPrincipal UUID userId) {
        return contacts.readOwn(userId)
                .map(details -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(details))
                .orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
    }

    @PutMapping
    public ResponseEntity<ContactDetails> save(@AuthenticationPrincipal UUID userId,
                                               @Valid @RequestBody ContactDetails details) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(contacts.saveOwn(userId, details));
    }
}
