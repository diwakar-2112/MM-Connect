package com.MM_CONNECT.api.profile.visibility;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

interface ProfileVisibilityRepository extends JpaRepository<ProfileVisibilityPolicy, Short> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select policy from ProfileVisibilityPolicy policy where policy.id = 1")
    Optional<ProfileVisibilityPolicy> findForUpdate();
}
