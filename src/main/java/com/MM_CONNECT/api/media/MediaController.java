package com.MM_CONNECT.api.media;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.UUID;

@RestController
@RequestMapping("/v1/media")
public class MediaController {

    private final PhotoUploadService photoUploadService;
    private final PhotoAccessService photoAccess;
    private final ProfilePhotoGallery gallery;

    public MediaController(PhotoUploadService photoUploadService, PhotoAccessService photoAccess, ProfilePhotoGallery gallery) {
        this.photoUploadService = photoUploadService;
        this.photoAccess = photoAccess;
        this.gallery = gallery;
    }

    @PostMapping("/upload-url")
    public ResponseEntity<UploadLinkResponse> getUploadUrl(@AuthenticationPrincipal UUID userId) {
        // We will default to .jpg for now
        UploadLinkResponse response = photoUploadService.generatePresignedPutUrl(userId, ".jpg");
        return ResponseEntity.ok(response);
    }
    @PostMapping("/confirm")
    public ResponseEntity<String> confirmPhotoUpload(
            @AuthenticationPrincipal UUID userId,
            @Valid @RequestBody PhotoConfirmRequest request) {

        photoUploadService.confirmAndSavePhoto(userId, request);
        return ResponseEntity.ok("Photo linked to profile successfully.");
    }

    @DeleteMapping("/photos/{photoId}")
    public ResponseEntity<Void> removePhoto(@AuthenticationPrincipal UUID userId, @PathVariable UUID photoId) {
        gallery.remove(userId, photoId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/photos/{photoId}/primary")
    public ResponseEntity<Void> setPrimaryPhoto(@AuthenticationPrincipal UUID userId, @PathVariable UUID photoId) {
        gallery.setPrimary(userId, photoId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/view")
    public ResponseEntity<String> viewPhoto(@AuthenticationPrincipal UUID userId, @RequestParam String fileKey) {

        photoAccess.requireView(userId, fileKey);
        String viewUrl = photoUploadService.generatePresignedGetUrl(fileKey);
        return ResponseEntity.ok(viewUrl);
    }
}
