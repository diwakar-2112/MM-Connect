package com.MM_CONNECT.api.config.version;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AppVersionPolicyRepository extends JpaRepository<AppVersionPolicy, Long> {
    Optional<AppVersionPolicy> findFirstByPlatformOrderByIdDesc(AppVersionPolicy.Platform platform);
}
