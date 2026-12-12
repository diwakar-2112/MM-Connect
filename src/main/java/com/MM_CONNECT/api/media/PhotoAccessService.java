package com.MM_CONNECT.api.media;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.connection.ConnectionRequestRepository;
import com.MM_CONNECT.api.matching.UserInteractionRepository;
import com.MM_CONNECT.api.profile.ProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
public class PhotoAccessService {
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final ProfilePhotoRepository photos;
    private final UserInteractionRepository interactions;
    private final ConnectionRequestRepository connections;

    public PhotoAccessService(UserRepository users, ProfileRepository profiles, ProfilePhotoRepository photos,
                              UserInteractionRepository interactions, ConnectionRequestRepository connections) {
        this.users = users;
        this.profiles = profiles;
        this.photos = photos;
        this.interactions = interactions;
        this.connections = connections;
    }

    public void requireView(UUID viewerId, String key) {
        ProfilePhoto photo = photos.findFirstByStorageKey(key)
                .orElseThrow(this::notFound);
        if (!canView(viewerId, photo)) throw notFound();
    }

    public boolean canView(UUID viewerId, ProfilePhoto photo) {
        User viewer = users.findById(viewerId).filter(this::active).orElse(null);
        if (viewer == null) return false;
        if (viewerId.equals(photo.getUserId())) return true;
        if (!viewer.isVerified() || !profiles.existsById(viewerId)) return false;
        if (!isEligibleMemberPhoto(viewerId, photo)) return false;
        return switch (photo.getVisibility()) {
            case "ALL_VERIFIED" -> true;
            case "ACCEPTED_ONLY" -> connections.existsBySenderIdAndReceiverIdAndStatus(viewerId, photo.getUserId(), "ACCEPTED")
                    || connections.existsBySenderIdAndReceiverIdAndStatus(photo.getUserId(), viewerId, "ACCEPTED");
            default -> false;
        };
    }

    public boolean canViewDiscoveryPreview(UUID viewerId, ProfilePhoto photo) {
        return photo.isPrimary() && "ALL_VERIFIED".equals(photo.getVisibility())
                && users.findById(viewerId).filter(this::active).isPresent()
                && isEligibleMemberPhoto(viewerId, photo);
    }

    private boolean isEligibleMemberPhoto(UUID viewerId, ProfilePhoto photo) {
        if (!"APPROVED".equals(photo.getModerationStatus())) return false;
        UUID targetId = photo.getUserId();
        return users.findById(targetId).filter(this::active).filter(User::isVerified).isPresent()
                && profiles.existsById(targetId)
                && !interactions.existsByActorIdAndTargetIdAndAction(viewerId, targetId, "BLOCKED")
                && !interactions.existsByActorIdAndTargetIdAndAction(targetId, viewerId, "BLOCKED");
    }

    private boolean active(User user) { return user.isActive() && user.getDeletedAt() == null; }
    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
    }
}
