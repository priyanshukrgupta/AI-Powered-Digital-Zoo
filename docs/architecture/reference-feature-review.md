# Reference project comparison

Reviewed the user-supplied `digital-zoo-management-main.zip` on 9 November 2026. The archive contains an Express/MySQL application with HTML pages, three animal photos, and video-upload controls. Its sample animal data describes six demonstration animals.

| Reference feature | Existing project | Integration work |
| --- | --- | --- |
| Animal browsing and filters | Public directory and profiles | Featured visitor collection, visible navigation and photo cards |
| Animal photos | Secure uploads and detail gallery | Reuse the three supplied photos and existing uploaded images |
| Animal and habitat videos | Additional capability needed | Bounded uploads, public playback and habitat browsing |
| Animal adoption | Additional capability needed | Owned symbolic adoption requests, Admin review and certificates |
| Adoption statistics and rankings | Additional capability needed | Counts from actual requests and visitor favourites |
| Birthday tracker | Exact/estimated birth fields exist | Calendar based on recorded exact birth dates |
| Origin world map | Private free-text origin field exists | Explicit public country metadata and geographic explorer |
| Interactive zoo map | Published landmarks, walkways and routing exist | Visitor discovery links plus versioned drag/keyboard/coordinate landmark editing |
| QR cards | Signed animal-profile QR endpoint exists | Searchable gallery and profile links |
| Medication and keeper visits | Clinical records, visits, prescriptions and tasks exist | Reuse permission-scoped workspaces |
| Stock, expiry, reports and charts | Actual inventory journal, reports and dashboards exist | Reuse existing management features |
| Activity monitor | Admin audit and operational notifications exist | Restrict dashboard audit activity to authorized Admins |
| Health predictor | Reference uses hard-coded risk weights | Clinical AI remains subject to the agreed Stage 2 approval |
| Zone “simulation” | Reference plays operator-uploaded video | Recorded habitat-video presentation |
| Audio | Reference synthesizes tones | Actual audio can accompany supplied video clips |

Visitor presentation uses real published records and clearly marked reference demonstration content. Exact birth dates and adoption outcomes come from recorded data. The reference import is an authorized Admin action with retry protection. Existing accounts and historical records retain their identity and ownership.

The listed Stage 1 integration is implemented. Clinical and operational features reuse the existing permission-scoped modules. The reference's fixed health-risk weights remain in the Stage 2 review scope. Its zone simulation is represented by actual uploaded recordings. The archive supplied no video clips. Three supplied photos are preserved, with individual demo-profile assignment only where identity matches. See [media decisions](reference-media.md), [verification](../verification/reference-experience.md) and [manual steps](../../README.md#explore-the-reference-collection). Full browser visual acceptance remains pending because Chrome computer-use access was denied.
