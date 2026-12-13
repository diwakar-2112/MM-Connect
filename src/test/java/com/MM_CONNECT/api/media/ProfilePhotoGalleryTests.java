package com.MM_CONNECT.api.media;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;

class ProfilePhotoGalleryTests {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void onlySchedulesStorageCleanupForAnObjectUnderTheMembersPrefix(boolean ownedKey) {
        var userId = UUID.randomUUID();
        var photoId = UUID.randomUUID();
        var key = "profiles/" + (ownedKey ? userId : UUID.randomUUID()) + "/fixture.jpg";
        var photo = new ProfilePhoto(userId, key, false);
        var users = mock(UserRepository.class);
        var photos = mock(ProfilePhotoRepository.class);
        var removals = mock(PhotoRemovalQueue.class);
        var gallery = new ProfilePhotoGallery(users, photos, removals);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(new User()));
        when(photos.findByIdAndUserId(photoId, userId)).thenReturn(Optional.of(photo));
        when(photos.findAllByUserIdAndStorageKey(userId, key)).thenReturn(List.of(photo));

        gallery.remove(userId, photoId);

        verify(photos).deleteAll(List.of(photo));
        verify(removals, times(ownedKey ? 1 : 0)).enqueue(key);
    }
}
