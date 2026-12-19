# TASK-0030 - Member push notification backend

- Status: backend and Firebase sender implemented on `feat/push-notifications`
- Requested by: project owner, 2026-12-18
- Related decision: [ADR-0022](../decisions/ADR-0022-member-push-delivery.md)

## Goal and scope

Prepare device registration, transactional job creation, Firebase delivery and
background retries for Android push. The closed-testing app targets Firebase
project `mm-connect-255c4` with package `com.milan.matrimony`. Flutter FCM
registration is still pending.

## Backend contract

These endpoints are enabled by `app.push-notifications.enabled=true` when a
provider adapter is available. They require a member access token and use the
identity from that token.

| Endpoint | Input | Result |
| --- | --- | --- |
| `PUT /v1/push/devices` | `{"installationId":"example_FID"}` | `200` with `{"deviceId":"<uuid>"}`. Repeated registration for the same member returns the same ID. An installation already linked to a different member returns `409`. |
| `DELETE /v1/push/devices/{deviceId}` | Device ID from registration | `204`. Only rows owned by the caller can be removed. |

The client saves the device ID and unlinks it using the current session before
switching accounts. Send the FID returned by FCM registration. The API device
ID identifies the backend binding. Keep the FID out of logs and message data.

| Event type | Recipient | Payload reference |
| --- | --- | --- |
| `CONNECTION_REQUEST_RECEIVED` | Recipient of the request | `requestId` |
| `CONNECTION_REQUEST_ACCEPTED` | Original sender | `requestId` |
| `PROFILE_APPROVED` | Member whose profile was reviewed | `reviewId` |
| `PROFILE_CHANGES_REQUIRED` | Member whose profile was reviewed | `reviewId` |

Data keys include `type` and stable `eventId` in addition to the reference.
The client owns navigation and loads current data through authenticated APIs.
Push text contains generic copy. No device data is included in the message.

## Acceptance criteria

- The member's successful domain action queues jobs in the same transaction.
  Existing device registrations receive independent jobs. Duplicate in-flight
  jobs share the unique device/event/subject key.
- The worker retries transient failures up to six total attempts and honors a
  longer provider backoff. Jobs expire in 24 hours.
- Unlink/account deletion removes pending deliveries by foreign key. Invalid
  provider registrations are unlinked. The worker drops connection jobs whose
  state or visibility changed before dispatch.
- With delivery disabled, current connection and profile-review behaviour
  continues with no notification queue writes.
- The Firebase sender uses Admin SDK 9.12.0 and the existing service-account
  mount. The configured push project must match the service account. Each send
  targets the configured Android package and respects the delivery expiry.

## Verification

| Check | Result | Coverage and limits |
| --- | --- | --- |
| Cached Maven 3.9.16, `-o -B -ntp "-Dtest=*Tests,!ApiApplicationTests" test` | 224 passed on 2026-12-19 | MockMvc authorization, event routing, worker and FCM responses, production config activation, and regression. |
| Isolated Maven `-Pproduction-image -Dmaven.test.skip=true package` | Passed after resolving uncached packaging plugin dependencies | Archive includes V21, push sender, Firebase Admin SDK 9.12.0 and production YAML. Docker and server startup were outside this check. |
| Flyway V21 and transactional queue on PostgreSQL | Not run | Needs an authorized disposable database for migration, rollback, competing workers and deletion checks. |
| Local credential project and Compose config | Passed | Local credential matches the confirmed Firebase project. Synthetic Compose config forwarded the three push settings with delivery off by default. |
| Firebase and Flutter Android delivery | Not run | Verify Lightsail project, send permission, FCM HTTP v1 and a registered Android test build. |

## Handoff

- [V21 migration](../../src/main/resources/db/migration/V21__add_member_push_notifications.sql)
- [Device API](../../src/main/java/com/MM_CONNECT/api/push/PushDeviceController.java)
- [Queue](../../src/main/java/com/MM_CONNECT/api/push/PushNotificationQueue.java)
- [Worker](../../src/main/java/com/MM_CONNECT/api/push/PushNotificationWorker.java)
- [Provider interface](../../src/main/java/com/MM_CONNECT/api/push/PushSender.java)
- [Firebase sender](../../src/main/java/com/MM_CONNECT/api/push/FirebasePushSender.java)
- [Lightsail configuration](../../deploy/README.md#android-push-on-lightsail)
