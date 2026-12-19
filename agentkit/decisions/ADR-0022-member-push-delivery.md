# ADR-0022 - Use PostgreSQL jobs for member push notifications

- Status: accepted. Firebase sender implemented on the feature branch.
- Date: 2026-12-18
- Related task: [TASK-0030](../tasks/TASK-0030-member-push-notifications.md)

## Context

Apna Rishta needs device-specific notifications for connection requests and profile
review decisions. The existing Spring Boot process owns both actions and their
PostgreSQL transactions.

## Decision

Save one delivery row per registered device in the transaction that commits the
request or review decision. A worker in the same Spring Boot process reads due
rows after commit. Use an independent result per device so a provider failure
only retries that device. Delete pending deliveries when an installation is
unlinked or its account is deleted.

Keep the push endpoints and worker disabled by default. Register installations
against the authenticated member account. The sender interface accepts an installation
ID, a generic message with routing IDs, and an expiry. The Firebase adapter
uses Admin SDK 9.12.0 and checks the configured Firebase project against the
mounted service account. Push request deadlines are scoped to the messaging
app so Firebase Auth keeps its existing options.

## Alternatives and consequences

Sending synchronously would tie API latency and success to the push provider.
An external queue would add infrastructure and require a strategy to coordinate
publication with the database commit. PostgreSQL gives us one commit and a
durable queue in the current deployment.

A worker crash after provider acceptance can cause a repeat send. The delivery
ID stays stable across attempts so the client has a deduplication key. Locking
the device and delivery during a send serializes unlink and retries with that
send. The adapter needs bounded network timeouts.

## Verification and revisit conditions

Validate transaction rollback, competing workers, and unlink/account deletion
against PostgreSQL. Verify Firebase account and actual Android delivery before
enabling the feature. Review worker isolation if throughput or scheduled-task
latency warrants it.
