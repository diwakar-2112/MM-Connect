package com.MM_CONNECT.api.auth;

import com.MM_CONNECT.api.admin.AdminVerificationController;
import com.MM_CONNECT.api.admin.AdminVerificationService;
import com.MM_CONNECT.api.admin.StaffAccessService;
import com.MM_CONNECT.api.admin.auth.*;
import com.MM_CONNECT.api.auth.dto.TokenResponse;
import com.MM_CONNECT.api.auth.otp.EmailOtpController;
import com.MM_CONNECT.api.auth.otp.EmailOtpService;
import com.MM_CONNECT.api.common.GlobalExceptionHandler;
import com.MM_CONNECT.api.config.SecurityRuleConfig;
import com.MM_CONNECT.api.config.version.AppVersionController;
import com.MM_CONNECT.api.config.version.AppVersionPolicy;
import com.MM_CONNECT.api.config.version.AppVersionPolicy.Platform;
import com.MM_CONNECT.api.config.version.AppVersionPolicyRepository;
import com.MM_CONNECT.api.config.version.AppVersionService;
import com.MM_CONNECT.api.media.ProfilePhoto.ModerationDecision;
import com.MM_CONNECT.api.profile.visibility.ProfileVisibilityController;
import com.MM_CONNECT.api.profile.visibility.ProfileVisibilityService;
import com.MM_CONNECT.api.push.PushDeviceController;
import com.MM_CONNECT.api.push.PushDeviceService;
import com.MM_CONNECT.api.verification.VerificationDtos.PhotoDecisionResult;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.time.Instant;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

class AdminSecurityTests {
    private static final String APP_VERSION_REQUEST = """
            {"platform":"android","latestVersion":"1.4.0","latestBuild":42,"minimumSupportedBuild":39,
             "storeUrl":"https://play.google.com/store/apps/details?id=com.example.mmconnect",
             "updateMessage":"Update MM-CONNECT to get the latest fixes."}
            """;
    private AnnotationConfigWebApplicationContext context;
    private User user;
    private JwtService jwt;
    private MockMvc mvc;
    private StaffAccount staff;

    @Configuration
    @EnableWebSecurity
    @EnableWebMvc
    @Import({SecurityRuleConfig.class, StaffSecurityConfig.class, GlobalExceptionHandler.class,
            StaffBootstrapRunner.class, AppVersionController.class, AppVersionService.class,
            AccountDeletionController.class, EmailOtpController.class, ProfileVisibilityController.class,
            PushDeviceController.class})
    static class TestConfig {
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean StaffAccountRepository staffAccounts() { return mock(StaffAccountRepository.class); }
        @Bean AppVersionPolicyRepository appVersionPolicies() { return mock(AppVersionPolicyRepository.class); }
        @Bean ProfileVisibilityService profileVisibility() { return mock(ProfileVisibilityService.class); }
        @Bean PushDeviceService pushDevices() { return mock(PushDeviceService.class); }
        @Bean StaffAuthService staffAuth() { return mock(StaffAuthService.class); }
        @Bean StaffAuthController staffController(StaffAuthService auth) { return new StaffAuthController(auth); }
        @Bean AppAuthService appAuth() { return mock(AppAuthService.class); }
        @Bean EmailOtpService emailOtp() { return mock(EmailOtpService.class); }
        @Bean AccountDeletionService accountDeletion() { return mock(AccountDeletionService.class); }
        @Bean AuthController authController(AppAuthService auth) { return new AuthController(auth); }
        @Bean MemberProbe probe() { return new MemberProbe(); }
        @Bean JwtService jwt() {
            var jwt = new JwtService();
            ReflectionTestUtils.setField(jwt, "secretKey", "TEST_ONLY_signing_key_for_isolated_security_tests");
            ReflectionTestUtils.setField(jwt, "accessTokenExpiration", 15L);
            ReflectionTestUtils.setField(jwt, "refreshTokenExpirationDays", 30L);
            return jwt;
        }
        @Bean JwtAuthFilter filter(JwtService jwt, UserRepository users) { return new JwtAuthFilter(jwt, users); }
        @Bean StaffAccessService staff(UserRepository users) { return new StaffAccessService(users); }
        @Bean AdminVerificationService verification() { return mock(AdminVerificationService.class); }
        @Bean AdminVerificationController controller(StaffAccessService staff, AdminVerificationService verification) {
            return new AdminVerificationController(verification, staff);
        }
    }

    @org.springframework.web.bind.annotation.RestController
    static class MemberProbe {
        @org.springframework.web.bind.annotation.GetMapping("/v1/test/member")
        String read() { return "member"; }
    }

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                "security.jwt.secret-key=TEST_ONLY_signing_key_for_isolated_security_tests",
                "security.jwt.access-token-expiration-minutes=15",
                "security.jwt.refresh-token-expiration-days=30",
                "app.push-notifications.enabled=true",
                "auth.email-otp.enabled=true");
        context.register(TestConfig.class);
        context.refresh();
        jwt = context.getBean(JwtService.class);
        user = new User();
        user.setId(UUID.randomUUID());
        user.setFirebaseUid("test-firebase-uid");
        when(context.getBean(UserRepository.class).findById(user.getId())).thenReturn(Optional.of(user));
        staff = new StaffAccount(user.getId(), "test.admin", "TEST_ONLY_unused_hash", Instant.now());
        staff.setPasswordChangeRequired(false);
        when(context.getBean(StaffAccountRepository.class).findById(user.getId())).thenReturn(Optional.of(staff));
        when(context.getBean(StaffAuthService.class).me(user.getId())).thenAnswer(invocation ->
                new StaffAuthDtos.Me(user.getId(), staff.getUsername(), user.getRole(),
                        staff.isPasswordChangeRequired(), List.of()));
        mvc = webAppContextSetup(context).addFilters((Filter) context.getBean("springSecurityFilterChain")).build();
    }

    @AfterEach
    void close() { if (context != null) context.close(); }

    @Test
    void pushDeviceRoutesRequireAMemberSessionAndUseTheAuthenticatedMemberId() throws Exception {
        var devices = context.getBean(PushDeviceService.class);
        String route = "/v1/push/devices";
        String payload = "{\"installationId\":\"test_installation-id\"}";
        UUID deviceId = UUID.randomUUID();
        mvc.perform(put(route).contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(route + "/" + deviceId)).andExpect(status().isUnauthorized());

        user.setRole("ROLE_ADMIN");
        String staff = "Bearer " + jwt.generateAccessToken(user);
        mvc.perform(put(route).header("Authorization", staff).contentType("application/json").content(payload))
                .andExpect(status().isForbidden());
        mvc.perform(delete(route + "/" + deviceId).header("Authorization", staff))
                .andExpect(status().isForbidden());
        verifyNoInteractions(devices);

        user.setRole("ROLE_USER");
        String member = "Bearer " + jwt.generateAccessToken(user);
        mvc.perform(put(route).header("Authorization", member).contentType("application/json")
                        .content("{\"installationId\":\"invalid fid\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(devices);
        when(devices.register(user.getId(), "test_installation-id")).thenReturn(deviceId);
        mvc.perform(put(route).header("Authorization", member).contentType("application/json").content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.deviceId").value(deviceId.toString()));
        mvc.perform(delete(route + "/" + deviceId).header("Authorization", member)).andExpect(status().isNoContent());
        verify(devices).unregister(user.getId(), deviceId);
    }

    @Test
    void emailOtpEndpointsArePublicAndRequireValidInput() throws Exception {
        var service = context.getBean(EmailOtpService.class);
        String address = "member@example.test";
        UUID id = UUID.randomUUID();
        when(service.start(address, "198.51.100.12")).thenReturn(new EmailOtpService.Challenge(id, 300, 60));
        when(service.verify(address, id, "012345")).thenReturn("test-custom-token");

        mvc.perform(post("/v1/auth/email-otp/start").contentType("application/json")
                        .content("{\"email\":\"invalid-email\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/auth/email-otp/verify").contentType("application/json")
                        .content("{\"email\":\"member@example.test\",\"challengeId\":\"" + id + "\",\"code\":\"12345\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);

        mvc.perform(post("/v1/auth/email-otp/start").contentType("application/json")
                        .content("{\"email\":\"member@example.test\"}").with(request -> {
                            request.setRemoteAddr("198.51.100.12");
                            return request;
                        }))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.challengeId").value(id.toString()))
                .andExpect(jsonPath("$.expiresInSeconds").value(300))
                .andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(post("/v1/auth/email-otp/verify").contentType("application/json")
                        .content("{\"email\":\"member@example.test\",\"challengeId\":\"" + id + "\",\"code\":\"012345\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.firebaseCustomToken").value("test-custom-token"));
    }

    @Test
    void deletionOtpRoutesRequireAValidMemberAndDoNotNeedARecipientAddress() throws Exception {
        var deletion = context.getBean(AccountDeletionService.class);
        String start = "/v1/account/deletion/otp/start";
        String verify = "/v1/account/deletion/otp/verify";
        UUID id = UUID.randomUUID();
        String code = "{\"challengeId\":\"" + id + "\",\"code\":\"012345\"}";
        mvc.perform(post(start)).andExpect(status().isUnauthorized());
        mvc.perform(post(verify).contentType("application/json").content(code))
                .andExpect(status().isUnauthorized());
        user.setRole("ROLE_ADMIN");
        String staff = "Bearer " + jwt.generateAccessToken(user);
        mvc.perform(post(start).header("Authorization", staff)).andExpect(status().isForbidden());
        mvc.perform(post(verify).header("Authorization", staff).contentType("application/json").content(code))
                .andExpect(status().isForbidden());
        verifyNoInteractions(deletion);

        user.setRole("ROLE_USER");
        String member = "Bearer " + jwt.generateAccessToken(user);
        when(deletion.startEmailConfirmation(eq(user.getId()), anyString()))
                .thenReturn(new EmailOtpService.Challenge(id, 300, 60));
        mvc.perform(post(start).header("Authorization", member))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.challengeId").value(id.toString()));
        mvc.perform(post(verify).header("Authorization", member).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(verify).header("Authorization", member).contentType("application/json").content(code))
                .andExpect(status().isAccepted());
        verify(deletion).verifyEmailAndDelete(user.getId(), id, "012345");
    }

    @Test
    void onlyTheAuthenticatedMemberCanRequestDeletionAndOldAccessStopsWorking() throws Exception {
        var deletion = context.getBean(AccountDeletionService.class);
        String path = "/v1/account/deletion";
        String request = "{\"firebaseToken\":\"fresh-firebase-token\"}";
        mvc.perform(post(path).contentType("application/json").content(request))
                .andExpect(status().isUnauthorized());
        user.setRole("ROLE_ADMIN");
        mvc.perform(post(path).contentType("application/json").content(request)
                        .header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(deletion);
        user.setRole("ROLE_USER");
        String authorization = "Bearer " + jwt.generateAccessToken(user);
        mvc.perform(post(path).header("Authorization", authorization)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        doAnswer(call -> {
            when(context.getBean(UserRepository.class).findById(user.getId())).thenReturn(Optional.empty());
            return null;
        }).when(deletion).requestDeletion(user.getId(), "fresh-firebase-token");
        mvc.perform(post(path).header("Authorization", authorization)
                        .contentType("application/json").content(request))
                .andExpect(status().isAccepted());
        mvc.perform(get("/v1/test/member").header("Authorization", authorization))
                .andExpect(status().isUnauthorized());
        verify(deletion).requestDeletion(user.getId(), "fresh-firebase-token");
    }

    @Test
    void missingTokenAndMemberTokensCannotAuthenticateStaff() throws Exception {
        mvc.perform(get("/v1/admin/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/admin/me").header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminAndSuperadminCanReadStaffSessionWithoutMemberOnboarding() throws Exception {
        for (String role : new String[] {"ROLE_ADMIN", "ROLE_SUPERADMIN"}) {
            user.setRole(role);
            mvc.perform(get("/v1/admin/me").header("Authorization", staffAuthorization()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(role))
                    .andExpect(header().string("Cache-Control", "no-store"));
        }
    }

    @Test
    void demotionAndSuspensionTakeEffectWithAnAlreadyIssuedToken() throws Exception {
        user.setRole("ROLE_ADMIN");
        String token = staffAuthorization();
        user.setRole("ROLE_USER");
        mvc.perform(get("/v1/admin/me").header("Authorization", token))
                .andExpect(status().isUnauthorized());
        user.setRole("ROLE_ADMIN");
        user.setActive(false);
        mvc.perform(get("/v1/admin/me").header("Authorization", token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void firebaseTokensNeverBecomeStaffSessionsAndStaffNeedNoFirebaseIdentity() throws Exception {
        String memberToken = jwt.generateAccessToken(user);
        user.setRole("ROLE_ADMIN");
        mvc.perform(get("/v1/admin/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isUnauthorized());
        user.setFirebaseUid(null);
        mvc.perform(get("/v1/admin/me").header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/admin/me").header("Authorization", staffAuthorization()))
                .andExpect(status().isOk());
    }

    @Test
    void adminDecisionRequiresAnInspectedNonnegativeVersionAndCorrectionFeedback() throws Exception {
        user.setRole("ROLE_ADMIN");
        String authorization = staffAuthorization();
        String prefix = "/v1/admin/verifications/" + UUID.randomUUID();
        mvc.perform(post(prefix + "/approve").header("Authorization", authorization)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(prefix + "/approve").header("Authorization", authorization)
                        .contentType("application/json").content("{\"expectedVersion\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(prefix + "/request-changes").header("Authorization", authorization)
                        .contentType("application/json").content("{\"expectedVersion\":0,\"feedback\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refreshTokensAreNeverAcceptedAsAccessTokens() throws Exception {
        user.setRole("ROLE_SUPERADMIN");
        mvc.perform(get("/v1/admin/me").header("Authorization", "Bearer " + jwt.generateRefreshToken(user)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void photoDecisionsRequireStaffAndReturnThePersistedStatus() throws Exception {
        UUID reviewId = UUID.randomUUID();
        UUID photoId = UUID.randomUUID();
        String path = "/v1/admin/verifications/" + reviewId + "/photos/" + photoId;
        mvc.perform(post(path + "/approve"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(path + "/reject").header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isUnauthorized());

        user.setRole("ROLE_ADMIN");
        staff.setPasswordChangeRequired(true);
        mvc.perform(post(path + "/approve").header("Authorization", staffAuthorization()))
                .andExpect(status().isForbidden());
        var verification = context.getBean(AdminVerificationService.class);
        verifyNoInteractions(verification);

        staff.setPasswordChangeRequired(false);
        when(verification.decidePhoto(user.getId(), reviewId, photoId, ModerationDecision.APPROVED))
                .thenReturn(new PhotoDecisionResult(photoId, "APPROVED"));
        when(verification.decidePhoto(user.getId(), reviewId, photoId, ModerationDecision.REJECTED))
                .thenReturn(new PhotoDecisionResult(photoId, "REJECTED"));
        mvc.perform(post(path + "/approve").header("Authorization", staffAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photoId").value(photoId.toString()))
                .andExpect(jsonPath("$.moderationStatus").value("APPROVED"));
        mvc.perform(post(path + "/reject").header("Authorization", staffAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.moderationStatus").value("REJECTED"));
    }

    @Test
    void staffTokensCannotAuthenticateMemberApis() throws Exception {
        user.setRole("ROLE_ADMIN");
        mvc.perform(get("/v1/test/member").header("Authorization", staffAuthorization()))
                .andExpect(status().isUnauthorized());
        user.setRole("ROLE_USER");
        mvc.perform(get("/v1/test/member").header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isOk());
    }

    @Test
    void flutterSessionKeepsTheOriginalEndpointAndResponse() throws Exception {
        when(context.getBean(AppAuthService.class).processFirebaseLogin("TEST_ONLY_firebase_id_token"))
                .thenReturn(new TokenResponse("TEST_ONLY_member_access", "TEST_ONLY_member_refresh", true));
        mvc.perform(post("/v1/auth/session").contentType("application/json")
                        .content("{\"firebaseToken\":\"TEST_ONLY_firebase_id_token\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isNewUser").value(true))
                .andExpect(jsonPath("$.accessToken").value("TEST_ONLY_member_access"))
                .andExpect(jsonPath("$.refreshToken").value("TEST_ONLY_member_refresh"));
    }

    @Test
    void temporaryPasswordCannotBypassRequiredChangeThroughDirectRoutes() throws Exception {
        user.setRole("ROLE_SUPERADMIN"); staff.setPasswordChangeRequired(true);
        String authorization = staffAuthorization();
        mvc.perform(get("/v1/admin/auth/me").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(true));
        for (String path : List.of("/v1/admin/me", "/v1/admin/verifications", "/v1/admin/staff")) {
            mvc.perform(get(path).header("Authorization", authorization))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        }
        mvc.perform(post("/v1/admin/verifications/" + UUID.randomUUID() + "/approve")
                        .header("Authorization", authorization).contentType("application/json").content("{\"expectedVersion\":0}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/v1/admin/auth/logout").header("Authorization", authorization))
                .andExpect(status().isNoContent());
        verify(context.getBean(StaffAuthService.class)).logout(user.getId());
    }

    @Test
    void temporaryPasswordMayReachTheValidatedPasswordChangeEndpoint() throws Exception {
        user.setRole("ROLE_ADMIN"); staff.setPasswordChangeRequired(true);
        mvc.perform(post("/v1/admin/auth/change-password").header("Authorization", staffAuthorization())
                        .contentType("application/json").content("{\"currentPassword\":\"TEST_ONLY_current\",\"newPassword\":\"TEST_ONLY_next_password\"}"))
                .andExpect(status().isOk());
        verify(context.getBean(StaffAuthService.class)).changePassword(eq(user.getId()), any());
    }

    @Test
    void adminCannotCreateListOrResetStaff() throws Exception {
        user.setRole("ROLE_ADMIN");
        String authorization = staffAuthorization();
        mvc.perform(get("/v1/admin/staff").header("Authorization", authorization)).andExpect(status().isForbidden());
        mvc.perform(post("/v1/admin/staff").header("Authorization", authorization)
                        .contentType("application/json").content("{\"username\":\"other.admin\",\"temporaryPassword\":\"TEST_ONLY_temporary\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/v1/admin/staff/" + UUID.randomUUID() + "/reset-password")
                        .header("Authorization", authorization).contentType("application/json")
                        .content("{\"temporaryPassword\":\"TEST_ONLY_temporary\"}"))
                .andExpect(status().isForbidden());
        verify(context.getBean(StaffAuthService.class), never()).createAdmin(any(), any());
    }

    @Test
    void appVersionPolicyIsPublicButManagementRequiresAnUnrestrictedSuperadminSession() throws Exception {
        mvc.perform(get("/v1/app-version").param("platform", "android"))
                .andExpect(status().isNoContent()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/v1/admin/app-versions").param("platform", "android"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", "Bearer " + jwt.generateAccessToken(user))
                        .contentType("application/json").content(APP_VERSION_REQUEST))
                .andExpect(status().isUnauthorized());

        user.setRole("ROLE_ADMIN");
        mvc.perform(get("/v1/admin/app-versions").param("platform", "android").header("Authorization", staffAuthorization()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", staffAuthorization())
                        .contentType("application/json").content(APP_VERSION_REQUEST))
                .andExpect(status().isForbidden());

        user.setRole("ROLE_SUPERADMIN");
        staff.setPasswordChangeRequired(true);
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", staffAuthorization())
                        .contentType("application/json").content(APP_VERSION_REQUEST))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        verify(context.getBean(AppVersionPolicyRepository.class), never()).save(any());
    }

    @Test
    void onlySuperadminCanReadAndUpdateProfileVisibility() throws Exception {
        String path = "/v1/admin/permissions/profile-visibility";
        String body = "{\"expectedVersion\":0,\"visibility\":{\"age\":false}}";
        var service = context.getBean(ProfileVisibilityService.class);

        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(patch(path).header("Authorization", "Bearer " + jwt.generateAccessToken(user))
                .contentType("application/json").content(body)).andExpect(status().isUnauthorized());

        user.setRole("ROLE_ADMIN");
        mvc.perform(get(path).header("Authorization", staffAuthorization())).andExpect(status().isForbidden());
        mvc.perform(patch(path).header("Authorization", staffAuthorization()).contentType("application/json")
                .content(body)).andExpect(status().isForbidden());
        verifyNoInteractions(service);

        user.setRole("ROLE_SUPERADMIN");
        when(service.getSettings(user.getId())).thenReturn(new ProfileVisibilityService.Settings(0, Map.of("age", true)));
        when(service.updateSettings(eq(user.getId()), any()))
                .thenReturn(new ProfileVisibilityService.Settings(1, Map.of("age", false)));
        mvc.perform(get(path).header("Authorization", staffAuthorization())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.visibility.age").value(true));
        mvc.perform(patch(path).header("Authorization", staffAuthorization()).contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.visibility.age").value(false));
        verify(service).updateSettings(eq(user.getId()), argThat(request ->
                request.expectedVersion().longValue() == 0 && !request.visibility().get("age").booleanValue()));
    }

    @Test
    void superadminPublishesVersionPolicyAndPublicResponseOmitsStaffMetadata() throws Exception {
        user.setRole("ROLE_SUPERADMIN");
        String auth = staffAuthorization();
        var policies = context.getBean(AppVersionPolicyRepository.class);
        when(policies.save(any(AppVersionPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(get("/v1/admin/app-versions").param("platform", "android").header("Authorization", auth))
                .andExpect(status().isNoContent());
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", auth)
                        .contentType("application/json").content(APP_VERSION_REQUEST))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.platform").value("android"))
                .andExpect(jsonPath("$.latestVersion").value("1.4.0"))
                .andExpect(jsonPath("$.latestBuild").value(42))
                .andExpect(jsonPath("$.minimumSupportedBuild").value(39))
                .andExpect(jsonPath("$.updatedAt").isString())
                .andExpect(jsonPath("$.updatedBy").value("test.admin"));

        var revisions = ArgumentCaptor.forClass(AppVersionPolicy.class);
        verify(policies).save(revisions.capture());
        when(policies.findFirstByPlatformOrderByIdDesc(Platform.ANDROID)).thenReturn(Optional.of(revisions.getValue()));
        mvc.perform(get("/v1/admin/app-versions").param("platform", "android").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.minimumSupportedBuild").value(39))
                .andExpect(jsonPath("$.updatedBy").value("test.admin"));
        mvc.perform(get("/v1/app-version").param("platform", "android"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.storeUrl").value("https://play.google.com/store/apps/details?id=com.example.mmconnect"))
                .andExpect(jsonPath("$.updateMessage").value("Update MM-CONNECT to get the latest fixes."))
                .andExpect(jsonPath("$.updatedAt").doesNotExist()).andExpect(jsonPath("$.updatedBy").doesNotExist());
        mvc.perform(get("/v1/app-version").param("platform", "ios")).andExpect(status().isNoContent());

        String ios = APP_VERSION_REQUEST.replace("\"android\"", "\"ios\"")
                .replace("https://play.google.com/store/apps/details?id=com.example.mmconnect",
                        "https://apps.apple.com/in/app/example/id123456789");
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", auth)
                        .contentType("application/json").content(ios))
                .andExpect(status().isOk()).andExpect(jsonPath("$.platform").value("ios"));
        mvc.perform(post("/v1/admin/app-versions").header("Authorization", auth).contentType("application/json")
                        .content(APP_VERSION_REQUEST.replace("\"minimumSupportedBuild\":39", "\"minimumSupportedBuild\":37")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.minimumSupportedBuild").value(37));
        verify(policies, times(3)).save(any(AppVersionPolicy.class));
    }

    @Test
    void invalidVersionPoliciesAreRejectedBeforeSaving() throws Exception {
        user.setRole("ROLE_SUPERADMIN");
        String auth = staffAuthorization();
        for (String request : List.of(
                APP_VERSION_REQUEST.replace("\"android\"", "\"web\""),
                APP_VERSION_REQUEST.replace("1.4.0", "1.4"),
                APP_VERSION_REQUEST.replace("\"latestBuild\":42", "\"latestBuild\":42.9"),
                APP_VERSION_REQUEST.replace("\"latestBuild\":42", "\"latestBuild\":\"42\""),
                APP_VERSION_REQUEST.replace("\"minimumSupportedBuild\":39", "\"minimumSupportedBuild\":0"),
                APP_VERSION_REQUEST.replace("\"minimumSupportedBuild\":39", "\"minimumSupportedBuild\":43"),
                APP_VERSION_REQUEST.replace("play.google.com", "play.google.com.example"),
                APP_VERSION_REQUEST.replace("https://", "http://"),
                APP_VERSION_REQUEST.replace("\"android\"", "\"ios\""))) {
            mvc.perform(post("/v1/admin/app-versions").header("Authorization", auth)
                            .contentType("application/json").content(request))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/v1/app-version").param("platform", "web")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/app-version")).andExpect(status().isBadRequest());
        verifyNoInteractions(context.getBean(AppVersionPolicyRepository.class));
    }

    @Test
    void revokedDeletedAndRoleChangedStaffTokensStopWorking() throws Exception {
        user.setRole("ROLE_ADMIN"); String old = staffAuthorization();
        staff.revokeTokens();
        mvc.perform(get("/v1/admin/auth/me").header("Authorization", old)).andExpect(status().isUnauthorized());
        String fresh = staffAuthorization(); user.setRole("ROLE_SUPERADMIN");
        mvc.perform(get("/v1/admin/auth/me").header("Authorization", fresh)).andExpect(status().isUnauthorized());
        fresh = staffAuthorization(); user.setDeletedAt(Instant.now());
        mvc.perform(get("/v1/admin/auth/me").header("Authorization", fresh)).andExpect(status().isUnauthorized());
    }

    @Test
    void staffSessionIsPublicButCannotBeCreatedUsingTheWrongBody() throws Exception {
        mvc.perform(post("/v1/admin/auth/session").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/admin/auth/session").contentType("application/json")
                        .content("{\"username\":\"test.admin\",\"password\":\"TEST_ONLY_password\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        verify(context.getBean(StaffAuthService.class)).login(any());
    }

    @Test
    void bootstrapIsOffAndMemberFilterIsNotRegisteredOutsideItsChain() {
        org.junit.jupiter.api.Assertions.assertTrue(context.getBeansOfType(StaffBootstrapRunner.class).isEmpty());
        var registration = (org.springframework.boot.web.servlet.FilterRegistrationBean<?>) context.getBean("memberJwtRegistration");
        org.junit.jupiter.api.Assertions.assertFalse(registration.isEnabled());
    }

    @Test
    void changingTemporaryPasswordThroughHttpUnlocksReviewAndRejectsTheOldTokenThenLogoutRevokesTheNewOne() throws Exception {
        user.setRole("ROLE_ADMIN"); staff.setPasswordChangeRequired(true);
        var encoder = context.getBean(org.springframework.security.crypto.password.PasswordEncoder.class);
        staff.setPasswordHash(encoder.encode("TEST_ONLY_current_password"));
        var repository = context.getBean(StaffAccountRepository.class);
        when(repository.lockByUserId(user.getId())).thenReturn(Optional.of(staff));
        var actual = new StaffAuthService(repository, context.getBean(UserRepository.class),
                context.getBean(StaffAccessService.class), mock(com.MM_CONNECT.api.admin.AuditEventRepository.class),
                mock(StaffBootstrapRepository.class), encoder, context.getBean(StaffTokenService.class), java.time.Clock.systemUTC());
        var auth = context.getBean(StaffAuthService.class);
        when(auth.changePassword(eq(user.getId()), any())).thenAnswer(invocation -> actual.changePassword(
                invocation.getArgument(0), invocation.getArgument(1)));
        doAnswer(invocation -> { actual.logout(invocation.getArgument(0)); return null; }).when(auth).logout(user.getId());
        String old = staffAuthorization();
        mvc.perform(post("/v1/admin/auth/change-password").header("Authorization", old).contentType("application/json")
                        .content("{\"currentPassword\":\"TEST_ONLY_current_password\",\"newPassword\":\"TEST_ONLY_new_password\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(false));
        mvc.perform(get("/v1/admin/me").header("Authorization", old)).andExpect(status().isUnauthorized());
        String fresh = staffAuthorization();
        mvc.perform(get("/v1/admin/me").header("Authorization", fresh)).andExpect(status().isOk());
        mvc.perform(post("/v1/admin/auth/logout").header("Authorization", fresh)).andExpect(status().isNoContent());
        mvc.perform(get("/v1/admin/me").header("Authorization", fresh)).andExpect(status().isUnauthorized());
    }

    private String staffAuthorization() {
        return "Bearer " + context.getBean(StaffTokenService.class).issue(user, staff);
    }
}
