package com.MM_CONNECT.api.profile.contact;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.profile.ProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

@Service
public class ContactDetailsService {
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final JdbcTemplate jdbc;

    public ContactDetailsService(UserRepository users, ProfileRepository profiles, JdbcTemplate jdbc) {
        this.users = users;
        this.profiles = profiles;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Optional<ContactDetails> readOwn(UUID userId) {
        users.findById(userId).filter(this::activeMember).orElseThrow(this::forbidden);
        return findSaved(userId);
    }

    @Transactional
    public ContactDetails saveOwn(UUID userId, ContactDetails details) {
        users.findByIdForUpdate(userId).filter(this::activeMember).orElseThrow(this::forbidden);
        if (!profiles.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Complete onboarding before editing contact details.");
        }
        upsert(userId, details);
        return details;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void saveForOnboarding(User user, ContactDetails details) {
        if (!activeMember(user)) throw forbidden();
        upsert(user.getId(), details);
    }

    private void upsert(UUID userId, ContactDetails details) {
        jdbc.update("""
                INSERT INTO member_contact_details (user_id, email, phone_number) VALUES (?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE
                   SET email = EXCLUDED.email, phone_number = EXCLUDED.phone_number
                """, userId, details.email(), details.phoneNumber());
    }

    // Accepted-connection reads authorize the caller before loading another member's details.
    public Optional<ContactDetails> findSaved(UUID userId) {
        return jdbc.query("""
                SELECT email, phone_number FROM member_contact_details WHERE user_id = ?
                """, (row, index) -> new ContactDetails(row.getString("email"), row.getString("phone_number")), userId)
                .stream().findFirst();
    }

    private boolean activeMember(User user) {
        return "ROLE_USER".equals(user.getRole()) && user.isActive() && user.getDeletedAt() == null;
    }

    private ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "An active member account is required.");
    }
}
