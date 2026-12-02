package com.MM_CONNECT.api.verification;

import com.MM_CONNECT.api.admin.AuditEventRepository;
import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.matching.MatchProfileRepository;
import com.MM_CONNECT.api.profile.PartnerPreferenceRepository;
import com.MM_CONNECT.api.profile.Profile;
import com.MM_CONNECT.api.profile.ProfileRepository;
import com.MM_CONNECT.api.profile.ProfileWriter;
import com.MM_CONNECT.api.profile.dto.EducationLevel;
import com.MM_CONNECT.api.profile.dto.OnboardingRequest;
import com.MM_CONNECT.api.profile.dto.SiblingDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class MemberVerificationServiceTests {
    private final UUID userId = UUID.randomUUID();
    private User user;
    private UserRepository users;
    private ProfileRepository profiles;
    private ProfileWriter writer;
    private ProfileReviewRepository reviews;
    private MemberVerificationService service;
    private final ReviewPayloadCodec codec = new ReviewPayloadCodec();

    @BeforeEach
    void setup() {
        users = mock(UserRepository.class);
        profiles = mock(ProfileRepository.class);
        writer = mock(ProfileWriter.class);
        reviews = mock(ProfileReviewRepository.class);
        user = new User();
        user.setId(userId);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(reviews.saveAndFlush(any(ProfileReview.class))).thenAnswer(invocation -> {
            ProfileReview review = invocation.getArgument(0);
            if (review.getId() == null) ReflectionTestUtils.setField(review, "id", UUID.randomUUID());
            return review;
        });
        service = new MemberVerificationService(users, profiles, writer, reviews, codec, mock(AuditEventRepository.class));
    }

    @Test
    void initialSubmissionStaysUnpublishedAndLocked() {
        var payload = payload();
        var response = service.submit(userId, payload, true);
        assertEquals("UNDER_REVIEW", response.status());
        assertFalse(response.discoveryFeedUnlocked());
        assertFalse(user.isVerified());
        verify(writer).write(userId, payload, false);
        verify(users).findByIdForUpdate(userId);
    }

    @Test
    void approvedMembersEditsDoNotOverwriteCanonicalProfileOrRemoveApproval() {
        user.setVerified(true);
        when(profiles.existsById(userId)).thenReturn(true);
        var response = service.submit(userId, payload(), false);
        assertTrue(response.discoveryFeedUnlocked());
        assertTrue(user.isVerified());
        verifyNoInteractions(writer);
        verify(reviews).saveAndFlush(any(ProfileReview.class));
    }

    @Test
    void newerSubmissionSupersedesPendingRevisionBeforeInserting() {
        ProfileReview previous = new ProfileReview(userId, codec.encode(payload()));
        when(profiles.existsById(userId)).thenReturn(true);
        when(reviews.findByUserIdAndStatus(userId, ReviewStatus.PENDING)).thenReturn(Optional.of(previous));
        service.submit(userId, payload(), false);
        assertEquals(ReviewStatus.SUPERSEDED, previous.getStatus());
        var order = inOrder(reviews);
        order.verify(reviews).findByUserIdAndStatus(userId, ReviewStatus.PENDING);
        order.verify(reviews).saveAndFlush(previous);
        order.verify(reviews).saveAndFlush(argThat(r -> r != previous && r.getStatus() == ReviewStatus.PENDING));
    }

    @Test
    void pendingEditStatusKeepsApprovedMemberUnlockedAndIncludesTheirDraft() {
        user.setVerified(true);
        when(profiles.existsById(userId)).thenReturn(true);
        var pending = new ProfileReview(userId, codec.encode(payload()));
        when(reviews.findFirstByUserIdOrderBySubmittedAtDescIdDesc(userId)).thenReturn(Optional.of(pending));
        var status = service.status(userId);
        assertFalse(status.profileLocked());
        assertEquals("PENDING", status.status());
        assertEquals(payload(), status.pendingSubmission());
    }

    @Test
    void rangeSurvivesReviewSerializationAndReplacesTheExactIncome() {
        var exact = payload();
        var range = codec.decode(codec.encode(exact)
                .replace("\"annualIncomeInr\":1000000", "\"annualIncomeInr\":\"7-8 LPA\""));
        var approvedPayload = codec.decode(codec.encode(range));

        var profile = new Profile();
        profile.setAnnualIncome(1000000L);
        when(profiles.findById(userId)).thenReturn(Optional.of(profile));
        var actualWriter = new ProfileWriter(profiles,
                mock(PartnerPreferenceRepository.class), mock(MatchProfileRepository.class));
        actualWriter.write(userId, approvedPayload, true);
        assertNull(profile.getAnnualIncome());
        assertEquals("7-8 LPA", profile.getAnnualIncomeRange());

        actualWriter.write(userId, exact, true);
        assertEquals(1000000L, profile.getAnnualIncome());
        assertNull(profile.getAnnualIncomeRange());
    }

    @Test
    void educationSurvivesReviewSerializationAndOldSubmissionsPreserveSavedLevels() {
        var legacy = payload();
        var education = new OnboardingRequest.EducationAndCareer("BACHELORS", "SCIENCE", "SOFTWARE", "EMPLOYED",
                1000000L, "Pune", null,
                new EducationLevel("Example School", EducationLevel.ScoreType.PERCENTAGE, "85.5"),
                new EducationLevel("Example Senior School", EducationLevel.ScoreType.PERCENTAGE, "90"),
                new EducationLevel("Example College", EducationLevel.ScoreType.GRADE, "A"));
        var request = new OnboardingRequest(legacy.profileCreatedFor(), legacy.basicDetails(), legacy.background(),
                education, legacy.locationAndFamily(), legacy.lifestyle(), legacy.partnerPreferences());
        var approved = codec.decode(codec.encode(request));
        assertEquals(education, approved.educationAndCareer());

        var profile = new Profile();
        when(profiles.findById(userId)).thenReturn(Optional.of(profile));
        var actualWriter = new ProfileWriter(profiles,
                mock(PartnerPreferenceRepository.class), mock(MatchProfileRepository.class));
        actualWriter.write(userId, approved, true);
        actualWriter.write(userId, codec.decode(codec.encode(legacy)), true);

        assertEquals(education.highSchool(), profile.getHighSchool());
        assertEquals(education.seniorSecondary(), profile.getSeniorSecondary());
        assertEquals(education.graduation(), profile.getGraduation());
        verify(profiles, times(2)).save(profile);
    }

    @Test
    void familyDetailsSurviveReviewAndSupportLegacySubmissionsAndExplicitClearing() {
        var legacy = payload();
        var family = new OnboardingRequest.LocationAndFamily("Pune", null, null, null, null, "1", null, null, null,
                "Example Father", "Example Mother",
                List.of(new SiblingDetail(SiblingDetail.Relation.BROTHER, "Example Brother", "Teacher")));
        var submission = new OnboardingRequest(legacy.profileCreatedFor(), legacy.basicDetails(), legacy.background(),
                legacy.educationAndCareer(), family, legacy.lifestyle(), legacy.partnerPreferences());
        String reviewJson = codec.encode(submission);
        var approved = codec.decode(reviewJson);
        assertEquals(family, approved.locationAndFamily());

        var profile = new Profile();
        when(profiles.findById(userId)).thenReturn(Optional.of(profile));
        var actualWriter = new ProfileWriter(profiles,
                mock(PartnerPreferenceRepository.class), mock(MatchProfileRepository.class));
        actualWriter.write(userId, approved, true);
        assertEquals("1", profile.getSiblings());
        actualWriter.write(userId, codec.decode(codec.encode(legacy)), true);
        assertEquals(family.fatherName(), profile.getFatherName());
        assertEquals(family.motherName(), profile.getMotherName());
        assertEquals(family.siblingDetails(), profile.getSiblingDetails());

        var emptyFamily = new OnboardingRequest.LocationAndFamily("Pune", null, null, null, null, "0", null, null, null,
                "", null, List.of());
        var clearedSubmission = new OnboardingRequest(legacy.profileCreatedFor(), legacy.basicDetails(), legacy.background(),
                legacy.educationAndCareer(), emptyFamily, legacy.lifestyle(), legacy.partnerPreferences());
        actualWriter.write(userId, codec.decode(codec.encode(clearedSubmission)), true);
        assertEquals("0", profile.getSiblings());
        assertEquals(List.of(), profile.getSiblingDetails());
        assertNull(profile.getFatherName());
        assertEquals(family.motherName(), profile.getMotherName());
    }

    @Test
    void duplicateOnboardingAndEditingMissingProfileDoNotSave() {
        when(profiles.existsById(userId)).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> service.submit(userId, payload(), true));
        when(profiles.existsById(userId)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.submit(userId, payload(), false));
        verifyNoInteractions(reviews, writer);
    }

    @Test
    void suspendedAccountCannotSubmitEvenAfterItHasAnAccessToken() {
        user.setActive(false);
        assertThrows(ResponseStatusException.class, () -> service.submit(userId, payload(), true));
        verifyNoInteractions(profiles, reviews, writer);
    }

    public static OnboardingRequest payload() {
        return new OnboardingRequest("MYSELF",
                new OnboardingRequest.BasicDetails("Example Member", "WOMAN", LocalDate.of(1995, 1, 1), 165, "NEVER_MARRIED", "HINDI"),
                new OnboardingRequest.Background("HINDU", "BAIRAGI", true, "RAMANANDI", "AGASTYA", null, null),
                new OnboardingRequest.EducationAndCareer("BACHELORS", "SCIENCE", "SOFTWARE", "EMPLOYED", 1000000L, "Pune"),
                new OnboardingRequest.LocationAndFamily("Pune", "Jaipur", "NUCLEAR", null, null, null, "Maharashtra", null, null),
                new OnboardingRequest.Lifestyle("VEGETARIAN", "NEVER", "NEVER", List.of("READING"), null),
                new OnboardingRequest.PartnerPreferencesDto(24, 35, List.of(), List.of(), List.of(), false, false, List.of()));
    }
}
