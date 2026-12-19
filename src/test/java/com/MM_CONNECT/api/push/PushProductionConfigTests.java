package com.MM_CONNECT.api.push;

import com.google.firebase.FirebaseApp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PushProductionConfigTests {
    private final ApplicationContextRunner productionContext = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues("spring.config.location=classpath:/application-prod.yml")
            .withUserConfiguration(FirebasePushConfiguration.class, PushDeviceController.class,
                    PushNotificationWorker.class)
            .withBean("firebaseSetupConfig", Object.class, Object::new)
            .withBean(PushDeviceService.class, () -> mock(PushDeviceService.class))
            .withBean(PushNotificationQueue.class, () -> mock(PushNotificationQueue.class))
            .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class));

    @TempDir
    Path temp;

    @Test
    void disabledByDefaultWithProductionSettingsAlone() {
        productionContext.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(PushSender.class)
                    .doesNotHaveBean(PushDeviceController.class)
                    .doesNotHaveBean(PushNotificationWorker.class);
        });
    }

    @Test
    void composeEnvironmentValuesEnableTheSenderAndDeviceRoutes() throws Exception {
        enabledContext("test-push-project").run(context -> {
            assertThat(context).hasSingleBean(PushSender.class)
                    .hasSingleBean(PushDeviceController.class)
                    .hasSingleBean(PushNotificationWorker.class);
            assertThat(context.getBean(FirebaseApp.class).getOptions().getProjectId()).isEqualTo("test-push-project");
            assertThat(context.getEnvironment().getProperty("app.push-notifications.android-package-name"))
                    .isEqualTo("com.milan.matrimony");
        });
    }

    @Test
    void enabledSenderRejectsCredentialsFromAnotherProject() throws Exception {
        enabledContext("other-project").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage(
                    "Push Firebase project does not match the configured service account.");
        });
    }

    private ApplicationContextRunner enabledContext(String expectedProject) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String encoded = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        String privateKey = "-----BEGIN PRIVATE KEY-----\n" + encoded + "\n-----END PRIVATE KEY-----\n";
        var json = new JsonMapper().writeValueAsString(Map.of(
                "type", "service_account",
                "project_id", "test-push-project",
                "client_id", "123456",
                "client_email", "sender@test-push-project.iam.gserviceaccount.com",
                "private_key_id", "test-key-id",
                "private_key", privateKey));
        Path credentialFixture = Files.writeString(temp.resolve("synthetic-service-account.json"), json);
        return productionContext.withPropertyValues(
                "PUSH_NOTIFICATIONS_ENABLED=true",
                "PUSH_FIREBASE_PROJECT_ID=" + expectedProject,
                "PUSH_ANDROID_PACKAGE_NAME=com.milan.matrimony",
                "firebase.credentials-location=" + credentialFixture.toUri());
    }
}
