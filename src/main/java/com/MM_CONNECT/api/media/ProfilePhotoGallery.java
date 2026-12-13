package com.MM_CONNECT.api.media;

import com.MM_CONNECT.api.auth.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class ProfilePhotoGallery {
    private final UserRepository users;
    private final ProfilePhotoRepository photos;
    private final PhotoRemovalQueue removals;

    public ProfilePhotoGallery(UserRepository users, ProfilePhotoRepository photos, PhotoRemovalQueue removals) {
        this.users = users;
        this.photos = photos;
        this.removals = removals;
    }

    @Transactional
    public void remove(UUID userId, UUID photoId) {
        lockAccount(userId);
        var photo = ownPhoto(userId, photoId);
        String storageKey = photo.getStorageKey();
        // Legacy confirmations could save the same object more than once.
        photos.deleteAll(photos.findAllByUserIdAndStorageKey(userId, storageKey));
        photos.flush();
        var gallery = photos.findProfilePhotos(userId);
        if (gallery.stream().noneMatch(ProfilePhoto::isPrimary)) {
            selectFirstApproved(gallery);
        }
        if (storageKey.startsWith("profiles/" + userId + "/") && !photos.existsByStorageKey(storageKey)) {
            removals.enqueue(storageKey);
        }
    }

    @Transactional
    public void setPrimary(UUID userId, UUID photoId) {
        lockAccount(userId);
        var photo = ownPhoto(userId, photoId);
        if (!isApproved(photo)) {
            var error = new ResponseStatusException(HttpStatus.CONFLICT, "Only an approved photo can be set as main.");
            error.getBody().setProperty("code", "PHOTO_NOT_APPROVED");
            throw error;
        }
        assignPrimary(photos.findProfilePhotos(userId), photo);
    }

    // The moderation service already holds the same member lock in its transaction.
    public void reconcilePrimaryAfterModeration(UUID userId) {
        var gallery = photos.findProfilePhotos(userId);
        if (gallery.stream().noneMatch(photo -> photo.isPrimary() && isApproved(photo))) {
            selectFirstApproved(gallery);
        }
    }

    private void selectFirstApproved(List<ProfilePhoto> gallery) {
        var candidate = gallery.stream().filter(this::isApproved).findFirst().orElse(null);
        if (candidate != null || gallery.stream().anyMatch(photo ->
                photo.isPrimary() && "REJECTED".equals(photo.getModerationStatus()))) {
            assignPrimary(gallery, candidate);
        }
    }

    private void assignPrimary(List<ProfilePhoto> gallery, ProfilePhoto selected) {
        if (selected != null && selected.isPrimary()) return;
        for (var photo : gallery) {
            if (photo.isPrimary()) {
                photo.setPrimary(false);
                photos.flush();
            }
        }
        if (selected != null) selected.setPrimary(true);
    }

    private boolean isApproved(ProfilePhoto photo) {
        return "APPROVED".equals(photo.getModerationStatus());
    }

    private ProfilePhoto ownPhoto(UUID userId, UUID photoId) {
        return photos.findByIdAndUserId(photoId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found."));
    }

    private void lockAccount(UUID userId) {
        users.findByIdForUpdate(userId).filter(user -> user.isActive() && user.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Account not found."));
    }
}
