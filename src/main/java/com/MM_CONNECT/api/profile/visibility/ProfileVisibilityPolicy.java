package com.MM_CONNECT.api.profile.visibility;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "profile_visibility_policy")
class ProfileVisibilityPolicy {
    @Id
    private Short id = 1;

    private long version;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Boolean> visibility = new LinkedHashMap<>();

    private Instant updatedAt;
    private UUID updatedByUserId;

    protected ProfileVisibilityPolicy() {}

    long version() { return version; }

    Map<String, Boolean> effectiveVisibility() {
        Map<String, Boolean> effective = new LinkedHashMap<>(ProfileVisibilityField.defaults());
        effective.replaceAll((field, defaultValue) -> visibility.getOrDefault(field, defaultValue));
        return effective;
    }

    void update(Map<String, Boolean> changes, Instant now, UUID actorId) {
        var next = new LinkedHashMap<>(visibility);
        next.putAll(changes);
        visibility = next;
        version++;
        updatedAt = now;
        updatedByUserId = actorId;
    }
}
