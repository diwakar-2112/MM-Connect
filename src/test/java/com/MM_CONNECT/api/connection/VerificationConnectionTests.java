package com.MM_CONNECT.api.connection;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.matching.UserInteractionRepository;
import com.MM_CONNECT.api.profile.ProfileRepository;
import com.MM_CONNECT.api.profile.contact.ContactDetailsService;
import com.MM_CONNECT.api.push.PushEvent;
import com.MM_CONNECT.api.push.PushNotificationQueue;
import com.MM_CONNECT.api.verification.MemberAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VerificationConnectionTests {
    @Test
    void initiallyUnverifiedMemberCannotUseAnyConnectionRouteEvenWithExistingProfile() {
        var users = mock(UserRepository.class);
        var profiles = mock(ProfileRepository.class);
        var requests = mock(ConnectionRequestRepository.class);
        var pushNotifications = mock(PushNotificationQueue.class);
        UUID id = UUID.randomUUID(), other = UUID.randomUUID();
        User user = new User(); user.setId(id);
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(profiles.existsById(id)).thenReturn(true);
        var controller = new ConnectionController(requests, profiles, users,
                new MemberAccessService(users, profiles), mock(UserInteractionRepository.class),
                mock(ContactDetailsService.class), pushNotifications);
        assertThrows(ResponseStatusException.class, () -> controller.sendRequest(id, other, null));
        assertThrows(ResponseStatusException.class, () -> controller.getSentRequests(id));
        assertThrows(ResponseStatusException.class, () -> controller.getReceivedRequests(id));
        assertThrows(ResponseStatusException.class, () -> controller.acceptRequest(id, other));
        assertThrows(ResponseStatusException.class, () -> controller.declineRequest(id, other));
        assertThrows(ResponseStatusException.class, () -> controller.withdrawRequest(id, other));
        var error = assertThrows(ResponseStatusException.class, () -> controller.getPartnerContact(id, other));
        assertEquals("VERIFICATION_REQUIRED", error.getBody().getProperties().get("code"));
        verifyNoInteractions(requests, pushNotifications);
    }

    @Test
    void acceptedLegacyConnectionKeepsItsAccountContactsUntilPersonalContactsAreSaved() {
        var users = mock(UserRepository.class);
        var profiles = mock(ProfileRepository.class);
        var requests = mock(ConnectionRequestRepository.class);
        var interactions = mock(UserInteractionRepository.class);
        var contacts = mock(ContactDetailsService.class);
        UUID viewerId = UUID.randomUUID(), partnerId = UUID.randomUUID(), requestId = UUID.randomUUID();
        User viewer = new User();
        viewer.setVerified(true);
        User legacyPartner = new User("+12025550105", "legacy-login@example.test");
        legacyPartner.setVerified(true);
        when(users.findById(viewerId)).thenReturn(Optional.of(viewer));
        when(users.findById(partnerId)).thenReturn(Optional.of(legacyPartner));
        when(profiles.existsById(viewerId)).thenReturn(true);
        when(profiles.existsById(partnerId)).thenReturn(true);
        var request = new ConnectionRequest(viewerId, partnerId, null);
        when(requests.findById(requestId)).thenReturn(Optional.of(request));
        var controller = new ConnectionController(requests, profiles, users,
                new MemberAccessService(users, profiles), interactions, contacts, mock(PushNotificationQueue.class));

        var pending = assertThrows(ResponseStatusException.class, () -> controller.getPartnerContact(viewerId, requestId));
        assertEquals(HttpStatus.FORBIDDEN, pending.getStatusCode());
        verifyNoInteractions(contacts);

        request.setStatus("ACCEPTED");
        var response = controller.getPartnerContact(viewerId, requestId);
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertNotNull(response.getBody());
        assertEquals("legacy-login@example.test", response.getBody().email());
        assertEquals("+12025550105", response.getBody().phoneNumber());
    }

    @Test
    void requestAndAcceptanceNotifyTheOtherParticipantOnlyOnSuccessfulTransition() {
        var requests = mock(ConnectionRequestRepository.class);
        var users = mock(UserRepository.class);
        var profiles = mock(ProfileRepository.class);
        var pushNotifications = mock(PushNotificationQueue.class);
        var controller = new ConnectionController(requests, profiles, users, new MemberAccessService(users, profiles),
                mock(UserInteractionRepository.class), mock(ContactDetailsService.class), pushNotifications);

        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        User approved = new User();
        approved.setVerified(true);
        when(users.findById(sender)).thenReturn(Optional.of(approved));
        when(users.findById(recipient)).thenReturn(Optional.of(approved));
        when(profiles.existsById(sender)).thenReturn(true);
        when(profiles.existsById(recipient)).thenReturn(true);
        var savedRequest = new ConnectionRequest(sender, recipient, null);
        ReflectionTestUtils.setField(savedRequest, "id", requestId);
        when(requests.save(any(ConnectionRequest.class))).thenReturn(savedRequest);
        when(requests.findById(requestId)).thenReturn(Optional.of(savedRequest));

        assertEquals(HttpStatus.CREATED, controller.sendRequest(sender, recipient, null).getStatusCode());
        assertThrows(ResponseStatusException.class, () -> controller.acceptRequest(sender, requestId));
        assertEquals(HttpStatus.OK, controller.acceptRequest(recipient, requestId).getStatusCode());
        assertThrows(ResponseStatusException.class, () -> controller.acceptRequest(recipient, requestId));

        var order = inOrder(pushNotifications);
        order.verify(pushNotifications).enqueue(recipient, PushEvent.CONNECTION_REQUEST_RECEIVED, requestId);
        order.verify(pushNotifications).enqueue(sender, PushEvent.CONNECTION_REQUEST_ACCEPTED, requestId);
        verifyNoMoreInteractions(pushNotifications);
    }
}
