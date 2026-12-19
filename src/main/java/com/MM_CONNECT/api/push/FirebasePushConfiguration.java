package com.MM_CONNECT.api.push;

import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.push-notifications", name = "enabled", havingValue = "true")
class FirebasePushConfiguration {
    @Bean(destroyMethod = "delete")
    @DependsOn("firebaseSetupConfig")
    FirebaseApp pushFirebaseApp(
            @Value("${firebase.credentials-location:classpath:firebase-admin.json}") Resource credentialsFile,
            @Value("${app.push-notifications.firebase-project-id:}") String projectId,
            @Value("${app.push-notifications.android-package-name:}") String packageName) throws IOException {
        if (projectId.isBlank() || packageName.isBlank()) {
            throw new IllegalStateException("Set the push Firebase project ID and Android package name.");
        }
        ServiceAccountCredentials credentials;
        try (var stream = credentialsFile.getInputStream()) {
            credentials = ServiceAccountCredentials.fromStream(stream);
        }
        if (!projectId.equals(credentials.getProjectId())) {
            throw new IllegalStateException("Push Firebase project does not match the configured service account.");
        }
        // Keep notification request timeouts separate from the existing Firebase Auth app.
        var options = FirebaseOptions.builder()
                .setCredentials(credentials)
                .setProjectId(projectId)
                .setConnectTimeout(2_000)
                .setReadTimeout(4_000)
                .setWriteTimeout(4_000)
                .build();
        return FirebaseApp.initializeApp(options, "member-push");
    }

    @Bean
    PushSender firebasePushSender(@Qualifier("pushFirebaseApp") FirebaseApp pushFirebaseApp,
                                 @Value("${app.push-notifications.android-package-name}") String packageName) {
        return new FirebasePushSender(FirebaseMessaging.getInstance(pushFirebaseApp), packageName, Clock.systemUTC());
    }
}
