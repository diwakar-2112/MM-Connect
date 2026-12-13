package com.MM_CONNECT.api.profile;

import com.MM_CONNECT.api.auth.User;
import com.MM_CONNECT.api.auth.UserRepository;
import com.MM_CONNECT.api.common.GlobalExceptionHandler;
import com.MM_CONNECT.api.connection.ConnectionRequestRepository;
import com.MM_CONNECT.api.matching.UserInteractionRepository;
import com.MM_CONNECT.api.media.PhotoUploadService;
import com.MM_CONNECT.api.media.ProfilePhotoRepository;
import com.MM_CONNECT.api.profile.dto.EducationLevel;
import com.MM_CONNECT.api.profile.dto.OnboardingRequest;
import com.MM_CONNECT.api.profile.dto.OnboardingResponse;
import com.MM_CONNECT.api.profile.dto.Qualification;
import com.MM_CONNECT.api.profile.dto.SiblingDetail;
import com.MM_CONNECT.api.profile.contact.ContactDetails;
import com.MM_CONNECT.api.profile.visibility.ProfileVisibilityField;
import com.MM_CONNECT.api.profile.visibility.ProfileVisibilityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class ProfileControllerTests {

    private static final ContactDetails PERSONAL_CONTACT = new ContactDetails("personal@example.test", "+12025550100");

    private static final String PROFILE_PAYLOAD = """
            {
              "profileCreatedFor": "MYSELF",
              "basicDetails": {"fullName": "Example", "gender": "MAN",
                "dateOfBirth": "1990-02-01", "maritalStatus": "NEVER_MARRIED"},
              "background": {"showCommunityOnProfile": false, "paternalGotra": "Test"},
              "educationAndCareer": %s,
              "locationAndFamily": {"currentCity": "Pune"},
              "lifestyle": {},
              "partnerPreferences": {"minAge": 24, "maxAge": 35}
            }
            """;

    private final UUID viewerId = UUID.randomUUID();
    private final UUID targetId = UUID.randomUUID();
    private UserRepository users;
    private ProfileRepository profiles;
    private ProfilePhotoRepository photos;
    private OnboardingManagerService onboarding;
    private MockMvc mvc;
    private ProfileVisibilityService visibility;
    private Profile targetProfile;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        profiles = mock(ProfileRepository.class);
        var preferences = mock(PartnerPreferenceRepository.class);
        photos = mock(ProfilePhotoRepository.class);
        var photoUrls = mock(PhotoUploadService.class);
        visibility = mock(ProfileVisibilityService.class);
        when(visibility.readForMember()).thenReturn(ProfileVisibilityField.defaults());
        var service = new ProfileViewService(users, profiles, mock(UserInteractionRepository.class),
                mock(ConnectionRequestRepository.class), photos, photoUrls, visibility);
        onboarding = mock(OnboardingManagerService.class);
        var controller = new ProfileController(profiles, preferences, photos, photoUrls,
                onboarding, service);

        User viewer = new User(null, "viewer@example.test");
        viewer.setId(viewerId);
        viewer.setVerified(true);
        User target = new User("1234567890", "private@example.test");
        target.setId(targetId);
        target.setVerified(true);
        when(users.findById(viewerId)).thenReturn(Optional.of(viewer));
        when(users.findById(targetId)).thenReturn(Optional.of(target));
        when(profiles.existsById(viewerId)).thenReturn(true);
        targetProfile = new Profile();
        targetProfile.setUserId(targetId);
        targetProfile.setFullName("Example Partner");
        targetProfile.setDateOfBirth(LocalDate.of(1995, 1, 1));
        targetProfile.setAnnualIncomeRange("12-15 LPA");
        targetProfile.setGraduation(new EducationLevel("Example College", EducationLevel.ScoreType.GRADE, "A"));
        targetProfile.setFatherName("Example Father");
        targetProfile.setMotherName("Example Mother");
        targetProfile.setSiblingDetails(List.of(new SiblingDetail(SiblingDetail.Relation.BROTHER, "Example Brother", null)));
        targetProfile.setCurrentState("Maharashtra");
        targetProfile.setNativeDistrict("Sikar");
        targetProfile.setWorkCity("Pune");
        targetProfile.setRelocationPreference("DEPENDS");
        when(profiles.findById(targetId)).thenReturn(Optional.of(targetProfile));
        when(photos.findProfilePhotos(targetId)).thenReturn(List.of());

        Profile ownProfile = new Profile();
        ownProfile.setUserId(viewerId);
        ownProfile.setDateOfBirth(LocalDate.of(1990, 2, 1));
        ownProfile.setAnnualIncome(750000L);
        when(profiles.findById(viewerId)).thenReturn(Optional.of(ownProfile));
        when(preferences.findById(viewerId)).thenReturn(Optional.of(new PartnerPreference()));
        when(photos.findAll()).thenReturn(List.of());
        when(photos.findProfilePhotos(viewerId)).thenReturn(List.of());

        mvc = standaloneSetup(controller, new OnboardingController(onboarding))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
                    }

                    @Override
                    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
                        return viewerId;
                    }
                }).build();
    }

    @Test
    void detailResponseIncludesLocationsWithoutPrivateAccountOrIncomeFields() throws Exception {
        mvc.perform(get("/v1/profiles/" + targetId))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.profileDetails.userId").value(targetId.toString()))
                .andExpect(jsonPath("$.profileDetails.fullName").value("Example Partner"))
                .andExpect(jsonPath("$.profileDetails.age").isNumber())
                .andExpect(jsonPath("$.profileDetails.currentState").value("Maharashtra"))
                .andExpect(jsonPath("$.profileDetails.nativeDistrict").value("Sikar"))
                .andExpect(jsonPath("$.profileDetails.workCity").value("Pune"))
                .andExpect(jsonPath("$.profileDetails.relocationPreference").value("DEPENDS"))
                .andExpect(jsonPath("$.photos").isArray())
                .andExpect(jsonPath("$.profileDetails.phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.email").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.dateOfBirth").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.annualIncome").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.annualIncomeRange").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.graduation.institutionName").value("Example College"))
                .andExpect(jsonPath("$.profileDetails.graduation.scoreValue").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.fatherName").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.motherName").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.siblingDetails").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.role").doesNotExist())
                .andExpect(jsonPath("$.partnerPreferences").doesNotExist());
    }

    @Test
    void globalVisibilityOmitsHiddenKeysFromRawJsonIncludingNestedRecords() throws Exception {
        targetProfile.setHighSchool(new EducationLevel("Example School", EducationLevel.ScoreType.PERCENTAGE,
                "86", "CBSE", null));
        targetProfile.setSeniorSecondary(new EducationLevel("Example School", EducationLevel.ScoreType.GRADE, "A"));
        targetProfile.setQualifications(List.of(new Qualification("MASTERS", "MBA", "Finance", "Example Institute")));
        targetProfile.setSiblingDetails(List.of(
                new SiblingDetail(SiblingDetail.Relation.BROTHER, "Example Private Name", "Engineer"),
                new SiblingDetail(SiblingDetail.Relation.SISTER, "Name Only", null)));
        targetProfile.setCommunity("Example Community");
        targetProfile.setShowCommunity(false);
        targetProfile.setProfessionDomain("OTHER");
        targetProfile.setProfessionOther("Example Profession");
        targetProfile.setInterests(List.of("Reading"));

        when(visibility.readForMember()).thenReturn(policy(Map.of(
                "schoolScores", true)));
        mvc.perform(get("/v1/profiles/" + targetId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.highSchool.institutionName").value("Example School"))
                .andExpect(jsonPath("$.profileDetails.highSchool.scoreValue").value("86"))
                .andExpect(jsonPath("$.profileDetails.professionOther").value("Example Profession"));

        when(visibility.readForMember()).thenReturn(policy(Map.of(
                "institutionNames", false, "schoolScores", false, "age", false,
                "profession", false, "interests", false)));
        mvc.perform(get("/v1/profiles/" + targetId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.highSchool.board").value("CBSE"))
                .andExpect(jsonPath("$.profileDetails.highSchool.institutionName").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.highSchool.scoreType").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.highSchool.scoreValue").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.seniorSecondary").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.graduation").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.qualifications[0].degree").value("MBA"))
                .andExpect(jsonPath("$.profileDetails.qualifications[0].institutionName").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.age").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.professionDomain").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.professionOther").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.interests").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.community").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.profileDetails.siblingDetails.length()").value(1))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].occupation").value("Engineer"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].name").doesNotHaveJsonPath());
    }

    private Map<String, Boolean> policy(Map<String, Boolean> changes) {
        var flags = new LinkedHashMap<>(ProfileVisibilityField.defaults());
        flags.putAll(changes);
        return flags;
    }

    @Test
    void meRouteStillReturnsTheOwnersExistingResponse() throws Exception {
        mvc.perform(get("/v1/profiles/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.userId").value(viewerId.toString()))
                .andExpect(jsonPath("$.profileDetails.dateOfBirth").exists())
                .andExpect(jsonPath("$.profileDetails.annualIncome").value(750000))
                .andExpect(jsonPath("$.profileDetails.highSchool").doesNotExist())
                .andExpect(jsonPath("$.profileDetails.siblingDetails").doesNotExist())
                .andExpect(jsonPath("$.partnerPreferences").exists());

        verifyNoInteractions(users);
        verifyNoInteractions(visibility);
    }

    @Test
    void bothProfileWriteRoutesAcceptLegacySalaryRangeLabels() throws Exception {
        String payload = PROFILE_PAYLOAD.formatted("{\"annualIncomeInr\": \"7-8 LPA\"}");
        var response = new OnboardingResponse("Submitted", viewerId, "UNDER_REVIEW", false);
        when(onboarding.finalizeSetup(eq(viewerId), any(), eq(PERSONAL_CONTACT))).thenReturn(response);
        when(onboarding.updateExistingProfile(eq(viewerId), any())).thenReturn(response);

        mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON).content(withContact(payload)))
                .andExpect(status().isCreated());
        mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        verify(onboarding).finalizeSetup(eq(viewerId), argThat(request ->
                request.educationAndCareer().annualIncomeInr() == null
                        && "7-8 LPA".equals(request.educationAndCareer().annualIncomeRange())), eq(PERSONAL_CONTACT));
        verify(onboarding).updateExistingProfile(eq(viewerId), argThat(request ->
                request.educationAndCareer().annualIncomeInr() == null
                        && "7-8 LPA".equals(request.educationAndCareer().annualIncomeRange())));
    }

    @Test
    void bothProfileWriteRoutesAcceptAllEducationLevels() throws Exception {
        String payload = PROFILE_PAYLOAD.formatted("""
                {
                  "highSchool": {"institutionName": "Example School", "scoreType": "Percentage", "scoreValue": "85.5"},
                  "seniorSecondary": {"institutionName": "Example Senior School", "scoreType": "GRADE", "scoreValue": "A+"},
                  "graduation": {"institutionName": "Example College", "scoreType": "Grade", "scoreValue": "9/10"}
                }
                """);
        var response = new OnboardingResponse("Submitted", viewerId, "UNDER_REVIEW", false);
        when(onboarding.finalizeSetup(eq(viewerId), any(), eq(PERSONAL_CONTACT))).thenReturn(response);
        when(onboarding.updateExistingProfile(eq(viewerId), any())).thenReturn(response);

        mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON).content(withContact(payload)))
                .andExpect(status().isCreated());
        mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());

        var submitted = ArgumentCaptor.forClass(OnboardingRequest.class);
        verify(onboarding).finalizeSetup(eq(viewerId), submitted.capture(), eq(PERSONAL_CONTACT));
        var request = submitted.getValue();
        verify(onboarding).updateExistingProfile(viewerId, request);
        var education = request.educationAndCareer();
        assertEquals(
                new EducationLevel("Example School", EducationLevel.ScoreType.PERCENTAGE, "85.5"), education.highSchool());
        assertEquals(
                new EducationLevel("Example Senior School", EducationLevel.ScoreType.GRADE, "A+"), education.seniorSecondary());
        assertEquals(
                new EducationLevel("Example College", EducationLevel.ScoreType.GRADE, "9/10"), education.graduation());
    }

    @Test
    void educationValidationRejectsIncompleteGraduationAndInvalidScores() throws Exception {
        for (String education : List.of(
                "{\"graduation\": {\"scoreType\": \"GRADE\", \"scoreValue\": \"A\"}}",
                "{\"highSchool\": {\"scoreType\": \"PERCENTAGE\", \"scoreValue\": \"\"}}",
                "{\"highSchool\": {\"scoreType\": \"PERCENTAGE\", \"scoreValue\": \"-1\"}}",
                "{\"seniorSecondary\": {\"institutionName\": \"Example\", \"scoreType\": \"PERCENTAGE\", \"scoreValue\": \"101\"}}",
                "{\"qualifications\": [{\"level\": \"MASTERS\"}]}",
                "{\"graduation\": {\"institutionName\": \"Example\", \"scoreType\": \"MARKS\", \"scoreValue\": \"45\"}}")) {
            mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON)
                            .content(withContact(PROFILE_PAYLOAD.formatted(education))))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(onboarding);
    }

    @Test
    void bothWritesAcceptBoardOnlySchoolsMultipleQualificationsAndExpandedFamilyDetails() throws Exception {
        String payload = PROFILE_PAYLOAD.formatted("""
                {"highSchool": {"board": "CBSE"}, "seniorSecondary": {"board": "CBSE", "stream": "SCIENCE_PCM"},
                 "qualifications": [{"level": "MASTERS", "degree": "MBA", "specialization": "Finance"},
                                    {"level": "BACHELORS", "degree": "B.Tech", "institutionName": null}],
                 "currentActivity": "WORKING_AND_STUDYING", "currentCourse": "Ph.D.", "preparingFor": null}
                """).replace("{\"currentCity\": \"Pune\"}", """
                {"currentCity": "Pune", "familyMemberCount": 5,
                 "siblingDetails": [
                   {"relation": "BROTHER", "education": {"level": "CLASS_10"}},
                   {"relation": "SISTER", "education": {"level": "CLASS_12", "stream": "SCIENCE_PCM", "status": "PURSUING"}},
                   {"relation": "BROTHER", "maritalStatus": "NEVER_MARRIED", "currentActivity": "STUDYING",
                    "education": {"level": "BACHELORS", "courseCategory": "Engineering", "degree": "B.Tech",
                                  "specialization": "Electronics", "status": "PURSUING"}}]}
                """);
        var response = new OnboardingResponse("Submitted", viewerId, "UNDER_REVIEW", false);
        when(onboarding.finalizeSetup(eq(viewerId), any(), eq(PERSONAL_CONTACT))).thenReturn(response);
        when(onboarding.updateExistingProfile(eq(viewerId), any())).thenReturn(response);

        mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON).content(withContact(payload)))
                .andExpect(status().isCreated());
        mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());

        var submitted = ArgumentCaptor.forClass(OnboardingRequest.class);
        verify(onboarding).finalizeSetup(eq(viewerId), submitted.capture(), eq(PERSONAL_CONTACT));
        var request = submitted.getValue();
        verify(onboarding).updateExistingProfile(viewerId, request);
        var education = request.educationAndCareer();
        assertEquals(new EducationLevel(null, null, null, "CBSE", null), education.highSchool());
        assertEquals("SCIENCE_PCM", education.seniorSecondary().stream());
        assertEquals(List.of(new Qualification("MASTERS", "MBA", "Finance", null),
                new Qualification("BACHELORS", "B.Tech", null, null)), education.qualifications());
        assertEquals("WORKING_AND_STUDYING", education.currentActivity());
        assertEquals("Ph.D.", education.currentCourse());
        assertEquals(5, request.locationAndFamily().familyMemberCountValue());
        assertEquals("CLASS_10", request.locationAndFamily().siblingDetails().get(0).education().level());
        assertEquals("SCIENCE_PCM", request.locationAndFamily().siblingDetails().get(1).education().stream());
        assertEquals("Electronics", request.locationAndFamily().siblingDetails().get(2).education().specialization());
    }

    @Test
    void familyMemberCountRequiresAPositiveJsonIntegerWhenProvided() throws Exception {
        var response = new OnboardingResponse("Submitted", viewerId, "UNDER_REVIEW", false);
        when(onboarding.updateExistingProfile(eq(viewerId), any())).thenReturn(response);
        String template = PROFILE_PAYLOAD.formatted("{}").replace("{\"currentCity\": \"Pune\"}",
                "{\"currentCity\": \"Pune\", \"familyMemberCount\": COUNT}");

        for (String invalid : List.of("0", "-2", "2.5", "5.0", "\"5\"", "true", "2147483648")) {
            mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON)
                            .content(template.replace("COUNT", invalid)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON)
                        .content(template.replace("COUNT", "null")))
                .andExpect(status().isOk());
        verify(onboarding).updateExistingProfile(eq(viewerId),
                argThat(request -> request.locationAndFamily().familyMemberCountValue() == null));
    }

    @Test
    void meRouteReturnsSavedEducationDetails() throws Exception {
        var profile = profiles.findById(viewerId).orElseThrow();
        profile.setHighSchool(new EducationLevel("Example School", EducationLevel.ScoreType.PERCENTAGE, "85.5", "CBSE", null));
        profile.setSeniorSecondary(new EducationLevel(null, null, null, "CBSE", "SCIENCE_PCM"));
        profile.setQualifications(List.of(new Qualification("MASTERS", "MBA", "Finance", null)));
        profile.setCurrentActivity("PREPARING");
        profile.setPreparingFor("Civil Services");
        profile.setProfessionOther("Example profession");
        profile.setWorkTypeOther("Example work type");

        mvc.perform(get("/v1/profiles/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.highSchool.institutionName").value("Example School"))
                .andExpect(jsonPath("$.profileDetails.highSchool.scoreType").value("PERCENTAGE"))
                .andExpect(jsonPath("$.profileDetails.highSchool.scoreValue").value("85.5"))
                .andExpect(jsonPath("$.profileDetails.highSchool.board").value("CBSE"))
                .andExpect(jsonPath("$.profileDetails.seniorSecondary.stream").value("SCIENCE_PCM"))
                .andExpect(jsonPath("$.profileDetails.qualifications[0].degree").value("MBA"))
                .andExpect(jsonPath("$.profileDetails.currentActivity").value("PREPARING"))
                .andExpect(jsonPath("$.profileDetails.preparingFor").value("Civil Services"))
                .andExpect(jsonPath("$.profileDetails.professionOther").value("Example profession"))
                .andExpect(jsonPath("$.profileDetails.workTypeOther").value("Example work type"))
                .andExpect(jsonPath("$.profileDetails.highSchool.percentageScoreValid").doesNotExist());
    }

    @Test
    void meRouteReturnsSavedRangeUnderItsOwnField() throws Exception {
        var profile = profiles.findById(viewerId).orElseThrow();
        profile.setAnnualIncome(null);
        profile.setAnnualIncomeRange("7-8 LPA");

        mvc.perform(get("/v1/profiles/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.annualIncome").value(nullValue()))
                .andExpect(jsonPath("$.profileDetails.annualIncomeRange").value("7-8 LPA"));
    }

    @Test
    void bothProfileWriteRoutesAcceptParentAndSiblingDetails() throws Exception {
        String payload = PROFILE_PAYLOAD.formatted("{}").replace("{\"currentCity\": \"Pune\"}", """
                {"currentCity": "Pune", "fatherName": "Example Father", "motherName": "Example Mother",
                 "siblingDetails": [{"relation": "Brother", "name": "Example Brother"},
                                    {"relation": "SISTER", "name": "Example Sister", "occupation": "Teacher"}]}
                """);
        var response = new OnboardingResponse("Submitted", viewerId, "UNDER_REVIEW", false);
        when(onboarding.finalizeSetup(eq(viewerId), any(), eq(PERSONAL_CONTACT))).thenReturn(response);
        when(onboarding.updateExistingProfile(eq(viewerId), any())).thenReturn(response);

        mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON).content(withContact(payload)))
                .andExpect(status().isCreated());
        mvc.perform(put("/v1/profiles/me").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());

        var captured = ArgumentCaptor.forClass(OnboardingRequest.class);
        verify(onboarding).finalizeSetup(eq(viewerId), captured.capture(), eq(PERSONAL_CONTACT));
        var request = captured.getValue();
        verify(onboarding).updateExistingProfile(viewerId, request);
        assertEquals("Example Father", request.locationAndFamily().fatherName());
        assertEquals("Example Mother", request.locationAndFamily().motherName());
        assertEquals(List.of(new SiblingDetail(SiblingDetail.Relation.BROTHER, "Example Brother", null),
                new SiblingDetail(SiblingDetail.Relation.SISTER, "Example Sister", "Teacher")),
                request.locationAndFamily().siblingDetails());
    }

    @Test
    void siblingValidationRequiresRelationAndALevelForSuppliedEducation() throws Exception {
        for (String entries : List.of("[{\"relation\": \"BROTHER\", \"education\": {}}]", "[{\"name\": \"Example\"}]",
                "[{\"relation\": \"COUSIN\", \"name\": \"Example\"}]", "[null]")) {
            String payload = PROFILE_PAYLOAD.formatted("{}").replace("{\"currentCity\": \"Pune\"}",
                    "{\"currentCity\": \"Pune\", \"siblingDetails\": " + entries + "}");
            mvc.perform(post("/v1/onboarding/complete").contentType(MediaType.APPLICATION_JSON).content(withContact(payload)))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(onboarding);
    }

    @Test
    void myProfileReturnsParentAndSiblingDetails() throws Exception {
        var profile = profiles.findById(viewerId).orElseThrow();
        profile.setFatherName("Example Father");
        profile.setMotherName("Example Mother");
        profile.setFamilyMemberCount(5);
        profile.setSiblingDetails(List.of(new SiblingDetail(SiblingDetail.Relation.SISTER, "Example Sister", null,
                "NEVER_MARRIED", new SiblingDetail.Education("BACHELORS", null, "Engineering", "B.Tech", "Electronics", "PURSUING"),
                "STUDYING", null)));

        mvc.perform(get("/v1/profiles/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileDetails.fatherName").value("Example Father"))
                .andExpect(jsonPath("$.profileDetails.motherName").value("Example Mother"))
                .andExpect(jsonPath("$.profileDetails.familyMemberCount").value(5))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].relation").value("SISTER"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].name").value("Example Sister"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].maritalStatus").value("NEVER_MARRIED"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].education.degree").value("B.Tech"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].currentActivity").value("STUDYING"))
                .andExpect(jsonPath("$.profileDetails.siblingDetails[0].occupation").doesNotExist());
    }

    private static String withContact(String biodata) {
        return """
                {"contactDetails": {"email": "%s", "phoneNumber": "%s"},
                """.formatted(PERSONAL_CONTACT.email(), PERSONAL_CONTACT.phoneNumber())
                + biodata.stripLeading().substring(1);
    }

    @Test
    void malformedUserIdReturnsBadRequest() throws Exception {
        mvc.perform(get("/v1/profiles/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'userId'."));

        verifyNoInteractions(users);
    }

    @Test
    void directProfileRequestRequiresOnboardingBeforeReadingTargetData() throws Exception {
        when(profiles.existsById(viewerId)).thenReturn(false);

        mvc.perform(get("/v1/profiles/" + targetId).param("profileLocked", "false"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ONBOARDING_REQUIRED"))
                .andExpect(jsonPath("$.detail").value("Please finish onboarding to view this profile."))
                .andExpect(jsonPath("$.profileDetails").doesNotExist())
                .andExpect(jsonPath("$.photos").doesNotExist());

        verify(users, never()).findById(targetId);
        verify(profiles, never()).findById(targetId);
        verifyNoInteractions(photos);
    }

    @Test
    void missingProfileReturnsNotFound() throws Exception {
        when(profiles.findById(targetId)).thenReturn(Optional.empty());

        mvc.perform(get("/v1/profiles/" + targetId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Profile not found"));
    }
}
