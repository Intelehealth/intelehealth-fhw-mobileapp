# cms-notifications

**Public API:** `NotificationsModule`, `CmsNotification`, `CmsAlert`, `NewAlert`

Notifications are informational ("your request was resolved"); alerts need an
acknowledgement (for example a breach notice).

| Call | CMS function | Notes |
|---|---|---|
| `notifications(principal)` | `list_notifications` | `Flow`: cache first, then refreshed. |
| `markRead(principal, id)` | `mark_notification_read` | Clears the cached list so a stale "unread" is not shown. |
| `alerts(principal)` | `list_alerts` | `Flow`: cache first, then refreshed. |
| `acknowledge(principal, id)` | `acknowledge_alert` | Clears the cached alert list. |
| `notifyAlert(principal, alert)` | `notify_alert` | Type and message required; returns the alert id. |

Request and response shapes are provisional (open questions B1, B24).
