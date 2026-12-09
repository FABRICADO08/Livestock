# Firebase notifications and scheduled reminders

## Data and access

- `notifications/{notificationId}` stores owner UID, type, title, body, target path, deduplication key, read state and creation time.
- Users can read only notifications whose `ownerUid` matches their Firebase UID.
- Clients cannot create, update or delete notifications directly. The `markMyNotificationRead` callable marks an owned notification as read.
- FCM tokens are stored under `users/{uid}/fcmTokens/{tokenHash}`. Token documents are not directly readable or writable by clients.

## Trusted callables

- `registerMyFcmToken` stores a hashed-token document ID and the token/platform metadata under the authenticated UID.
- `unregisterMyFcmToken` removes only the caller's token.
- `markMyNotificationRead` verifies notification ownership before setting its read timestamp.

## Scheduled reminders

`scheduledLivestockReminders` runs daily at 08:00 Africa/Johannesburg and currently generates:
- Health follow-up reminders for health records whose `nextDueDate` is due or overdue.
- Low medication stock alerts when quantity is at or below the configured threshold.
- Medication expiry alerts for expired batches and batches expiring within 30 days.

Notification IDs are deterministic hashes of owner UID plus the reminder event key. This prevents duplicate notifications when scheduled invocations retry. FCM push delivery is attempted after the in-app notification document is created; an unavailable push token does not discard the in-app notification.

## Deployment and remaining work

- These functions require a deployed Firebase Functions release and Cloud Scheduler permissions. They are not deployed by the Hosting-only workflow.
- App Check enforcement remains staged until web/Android provider setup and enforcement are verified.
- FCM token registration must be connected in the Android client and web push client; notification list/read UI migration remains outstanding.
- Breeding expected-birth reminders, notification preferences, timezone-specific user schedules and delivery retry dashboards remain future work.
