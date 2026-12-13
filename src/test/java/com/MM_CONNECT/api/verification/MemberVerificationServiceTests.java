package com.MM_CONNECT.api.verification;

import com.MM_CONNECT.api.admin.AuditEventRepository;
import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.matching.MatchProfileRepository;
import com.MM_CONNECT.api.profile.PartnerPreferenceRepository;
import com.MM_CONNECT.api.profile.Profile;
import com.MM_CONNECT.api.profile.ProfileRepository;
import com.MM_CONNECT.api.profile.ProfileWriter;
import com.MM_CONNECT.api.profile.contact.ContactDetails;
import com.MM_CONNECT.api.profile.contact.ContactDetailsService;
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
    private final ContactDetails personal = new ContactDetails("personal@example.test", "+12025550100");
    private User user;
    private UserRepository users;
    private ProfileRepository profiles;
    private ProfileWriter writer;
    private ProfileReviewRepository reviews;
    private MemberVerificationService service;
    private ContactDetailsService contacts;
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
        contacts = mock(ContactDetailsService.class);
        service = new MemberVerificationService(users, profiles, writer, reviews, codec, mock(AuditEventRepository.class),
                contacts);
    }

    @Test
    void initialSubmissionStaysUnpublishedAndLocked() {
        var payload = payload();
        var response = service.submitInitial(userId, payload, personal);
        assertEquals("UNDER_REVIEW", response.status());
        assertFalse(response.discoveryFeedUnlocked());
        assertFalse(user.isVerified());
        verify(writer).write(userId, payload, false);
        verify(users).findByIdForUpdate(userId);
        verify(contacts).saveForOnboarding(user, personal);
    }

    @Test
    void initialSubmissionRequiresPersonalContactsBeforeWritingAReview() {
        var failure = assertThrows(ResponseStatusException.class, () -> service.submitInitial(userId, payload(), null));
        assertEquals(400, failure.getStatusCode().value());
        assertEquals("CONTACT_DETAILS_REQUIRED", failure.getBody().getProperties().get("code"));
        verifyNoInteractions(writer, reviews, contacts);
    }

    @Test
    void approvedMembersEditsDoNotOverwriteCanonicalProfileOrRemoveApproval() {
        user.setVerified(true);
        when(profiles.existsById(userId)).thenReturn(true);
        var response = service.submitEdit(userId, payload());
        assertTrue(response.discoveryFeedUnlocked());
        assertTrue(user.isVerified());
        verifyNoInteractions(writer);
        verifyNoInteractions(contacts);
        verify(reviews).saveAndFlush(any(ProfileReview.class));
    }

    @Test
    void newerSubmissionSupersedesPendingRevisionBeforeInserting() {
        ProfileReview previous = new ProfileReview(userId, codec.encode(payload()));
        when(profiles.existsById(userId)).thenReturn(true);
        when(reviews.findByUserIdAndStatus(userId, ReviewStatus.PENDING)).thenReturn(Optional.of(previous));
        service.submitEdit(userId, payload());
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
    void expandedBiodataSurvivesReviewAndWritesWithoutLosingDataFromOlderPayloads() {
        String legacy = codec.encode(payload());
        String expanded = legacy.replace("\"employmentType\":\"EMPLOYED\"", """
                "employmentType":"Other", "professionOther":"Example profession", "workTypeOther":"Example work type",
                "highSchool":{"board":"CBSE"}, "seniorSecondary":{"board":"CBSE","stream":"SCIENCE_PCM"},
                "qualifications":[{"level":"MASTERS","degree":"MBA"},{"level":"BACHELORS","degree":"B.Tech"}],
                "currentActivity":"PREPARING", "preparingFor":"Civil Services"
                """).replace("\"professionDomain\":\"SOFTWARE\"", "\"professionDomain\":\"OTHER\"")
                .replace("\"familyType\":\"NUCLEAR\"", """
                        "familyType":"NUCLEAR", "familyMemberCount":5,
                        "siblingDetails":[{"relation":"SISTER","currentActivity":"STUDYING",
                          "education":{"level":"BACHELORS","degree":"B.Tech","specialization":"Electronics","status":"PURSUING"}}]
                        """);
        var submitted = codec.decode(expanded);
        var approved = codec.decode(codec.encode(submitted));
        assertEquals(submitted, approved);

        var profile = new Profile();
        profile.setHighSchool(new EducationLevel("Example school", EducationLevel.ScoreType.PERCENTAGE, "85"));
        when(profiles.findById(userId)).thenReturn(Optional.of(profile));
        var actualWriter = new ProfileWriter(profiles,
                mock(PartnerPreferenceRepository.class), mock(MatchProfileRepository.class));
        actualWriter.write(userId, approved, true);
        assertEquals(new EducationLevel("Example school", EducationLevel.ScoreType.PERCENTAGE, "85", "CBSE", null),
                profile.getHighSchool());
        assertEquals("SCIENCE_PCM", profile.getSeniorSecondary().stream());
        assertEquals(approved.educationAndCareer().qualifications(), profile.getQualifications());
        assertEquals("PREPARING", profile.getCurrentActivity());
        assertEquals("Civil Services", profile.getPreparingFor());
        assertEquals("Example profession", profile.getProfessionOther());
        assertEquals("Example work type", profile.getWorkTypeOther());
        assertEquals(5, profile.getFamilyMemberCount());
        assertEquals(approved.locationAndFamily().siblingDetails(), profile.getSiblingDetails());

        String olderEdit = legacy.replace("\"employmentType\":\"EMPLOYED\"", """
                "employmentType":"EMPLOYED", "highSchool":{"institutionName":"Updated school","scoreType":"GRADE","scoreValue":"A"}
                """);
        actualWriter.write(userId, codec.decode(olderEdit), true);
        assertEquals(new EducationLevel("Updated school", EducationLevel.ScoreType.GRADE, "A", "CBSE", null),
                profile.getHighSchool());
        assertEquals(5, profile.getFamilyMemberCount());
        assertEquals("PREPARING", profile.getCurrentActivity());
        assertEquals(approved.educationAndCareer().qualifications(), profile.getQualifications());
        assertEquals(approved.locationAndFamily().siblingDetails(), profile.getSiblingDetails());
        assertNull(profile.getProfessionOther());
        assertNull(profile.getWorkTypeOther());

        String activityEdit = legacy.replace("\"employmentType\":\"EMPLOYED\"", """
                "employmentType":"EMPLOYED", "currentActivity":"STUDYING", "currentCourse":"Ph.D.", "qualifications":[]
                """);
        actualWriter.write(userId, codec.decode(activityEdit), true);
        assertEquals("STUDYING", profile.getCurrentActivity());
        assertEquals("Ph.D.", profile.getCurrentCourse());
        assertNull(profile.getPreparingFor());
        assertEquals(List.of(), profile.getQualifications());

        var notWorking = codec.decode(activityEdit.replace("\"STUDYING\", \"currentCourse\":\"Ph.D.\"", "\"NOT_WORKING\""));
        actualWriter.write(userId, notWorking, true);
        assertEquals("NOT_WORKING", profile.getCurrentActivity());
        assertNull(profile.getCurrentCourse());
    }

    @Test
    void duplicateOnboardingAndEditingMissingProfileDoNotSave() {
        when(profiles.existsById(userId)).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> service.submitInitial(userId, payload(), personal));
        when(profiles.existsById(userId)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.submitEdit(userId, payload()));
        verifyNoInteractions(reviews, writer, contacts);
    }

    @Test
    void suspendedAccountCannotSubmitEvenAfterItHasAnAccessToken() {
        user.setActive(false);
        assertThrows(ResponseStatusException.class, () -> service.submitInitial(userId, payload(), personal));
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
