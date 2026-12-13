package com.MM_CONNECT.api.profile.dto;

import com.MM_CONNECT.api.profile.PartnerPreference;
import com.MM_CONNECT.api.profile.Profile;

import java.util.List;
import java.util.UUID;

public record MyProfileResponse(
        Profile profileDetails,
        PartnerPreference partnerPreferences,
        List<PhotoViewDto> photos
) {
    public record PhotoViewDto(
            UUID photoId,
            String photoUrl, // This will hold the 60-minute S3/MinIO link!
            boolean isPrimary,
            String moderationStatus
    ) {}
}
