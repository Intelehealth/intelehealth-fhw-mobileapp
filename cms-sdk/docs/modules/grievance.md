# cms-grievance

**Public API:** `GrievanceModule`, `NewGrievance`, `GrievanceRef`, `GrievanceSummary`,
`Grievance`, `GrievanceMessage`, `AttachmentInfo`, `Attachment`

Grievance redressal with tracking (DPDP Act, Section 13). Refused with `PolicyViolation`
when the pack has no in-app redressal.

| Call | CMS function |
|---|---|
| `submit(principal, grievance)` | `submit_grievance` |
| `grievance(principal, id)` | `get_grievance` (messages and attachment list included) |
| `grievances(principal)` | `list_user_grievances` (`Flow`, cache first) |
| `addMessage(principal, id, text)` | `add_grievance_communication` |
| `attach(principal, id, attachment)` | `upload_grievance_attachment` |
| `attachment(principal, id, attachmentId)` | `get_grievance_attachment` |
| `feedback(principal, id, rating, comment)` | `submit_grievance_feedback` (rating 1 to 5) |

Attachments are sent as Base64 in JSON (`content_base64`, `file_name`, `content_type`).
Before any call the SDK checks the type against the pack (DPDP: PDF, PNG, JPEG, plain text)
and the size against `grievance.maxAttachmentBytes` (default 5 MB), returning
`AttachmentTooLarge` like the server's 413. Files stay in memory; nothing is written to disk.

Request and response shapes are provisional (open questions B1, B23).
