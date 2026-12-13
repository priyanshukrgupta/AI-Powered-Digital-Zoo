# Authentication and account administration

Phase 3 reuses the existing MySQL/MongoDB instances, environment loader and port 8180. V002 is additive; it does not replace V001 or reset databases. MongoDB does not store identity, passwords or sessions.

Run once from the workspace root to create persistent random authentication/encryption keys:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-AuthSecrets.ps1
```

Existing keys are preserved. Keep ignored `.runtime/auth/auth.properties` private and backed up separately; do not regenerate it on every start. The existing `.env` database settings remain unchanged.

Build/start with the existing commands:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Build
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Invoke-Backend.ps1 -Task Run
```

To initialize the first administrator, with the backend stopped, run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Initialize-FirstAdmin.ps1
```

Alternatively, double-click root `INITIALIZE_FIRST_ADMIN.bat`. It opts into resuming the already provisioned databases, refuses an occupied backend port, and calls this same workflow. The command prompts for an email, name and concealed password, creates the first ADMIN only when none exists, and closes its non-web application afterward. It never prints the password or embeds it in arguments/files. There are no hardcoded/default login credentials. Existing administrators (including inactive/pending accounts) cannot be bypassed by rerunning bootstrap. Use at least 12 characters, at most 72 UTF-8 bytes. Public registration always creates VISITOR, and rejects role/permission fields. This setup has no reset/additional-Admin operation. Use the sign-in page's Forgot Password link for recovery.

Start the frontend normally with `cd frontend; npm run dev`. Pages include `/login`, `/register`, `/forgot-password`, `/reset-password?token=…`, `/activate-staff?token=…`, `/profile`, `/admin`, `/staff`, `/visitor`, and `/admin/accounts`. Admin accounts with `user.manage` can invite staff, select designation/additional grants, manage account status, and use **Add Admin** to invite another Admin by name/email without an employment profile. Account search covers names, registered emails and role codes. Invited Admins and staff choose their password through the existing one-use activation link; the legacy route and `STAFF_ACTIVATION` token purpose are retained for compatibility, with generic account-activation UI and role-specific email/audit actions. Inactive accounts and revoked sessions cannot continue using existing access tokens. The last active administrator cannot be removed/deactivated/demoted, including when another Admin is pending activation.

The local `dev` profile defaults to **auto**: without SMTP host/username/password, private file messages appear under `.runtime/mail` and are clearly labeled as development delivery. Explicit `AUTH_MAIL_MODE=file` preserves this behavior even when SMTP settings exist. SMTP uses the same encrypted transactional outbox and secure links; no passwords are emailed. Only token digests are stored in action-token tables. V012 adds channel/acceptance/lease metadata without deleting historical records. Failed deliveries retain encrypted intent and retry up to ten times, one minute apart; delivered/expired payloads are scrubbed. A reset request still returns the same response for unknown and known addresses and never returns the token. Reset/activation links remain expiring and one-use; password changes/reset revoke existing sessions and outstanding links.

For Gmail on this laptop, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGmail.ps1` once under your normal Windows account. The sender and DPAPI current-user encrypted Google App Password are saved only in Git-ignored `.runtime/gmail/settings.json`. Stop/start with the existing launchers; only the backend child receives the existing Spring Mail environment variables. No Windows User/Machine variables or `.env` files are edited. Missing setup preserves existing auto/file behavior; unreadable saved settings stop startup with rerun guidance. STARTTLS, server identity verification and five-second transport timeouts remain configured. See [setup and Forgot Password testing](../../README.md#gmail-staff-invitations-for-a-college-demonstration). Tests use dummy settings and loopback fixtures; actual Gmail acceptance/inbox delivery requires the operator's locally entered credentials. Production still needs HTTPS, `AUTH_COOKIE_SECURE=true`, trusted exact origins, a reachable frontend URL and strong private keys. The dev profile's non-Secure cookies are only for loopback HTTP development.

Admin Accounts & staff separately shows Pending, Sent, Activated, Expired and Failed invitation states. Sent requires a recorded SMTP acceptance; a successful file write is Pending / Local file ready / Not emailed. The table refreshes every five seconds. Mail transport errors expose only safe codes. A replacement invitation preserves the account and history, invalidates earlier links and uses a fresh 48-hour token. Only an Admin with user.manage can reissue a pending Admin/staff invitation. Old records without delivery/activation metadata are labeled untracked rather than assigned an invented outcome. Admin initialization guard, account recovery semantics and existing Admin-role protections are unchanged. New audit actions are `ADMIN_INVITED`, `ADMIN_INVITATION_REISSUED` and `ADMIN_ACTIVATED`.

JWT access tokens last ten minutes by default and live only in frontend memory. Refresh tokens are random, stored hashed in MySQL, and carried in HttpOnly SameSite=Strict cookies under `/api/v1/auth`. Rotation is serialized; replay revokes the complete session family. Browser refresh uses one in-flight promise plus a cross-tab lock where supported. Logout revokes the family and clears its cookie. JWT validation pins HS256, validates signature/issuer/audience/expiration, and checks current account/security-version/session/permissions in MySQL. The frontend does not automatically replay a business mutation after an ambiguous failure.

Auth mutations require CSRF protection; refresh/logout also require a trusted Origin. The frontend obtains `/api/v1/auth/csrf` and uses the XSRF-TOKEN cookie/X-XSRF-TOKEN header. JWT bearer-only business commands are not authenticated by cookies. CORS uses explicit origins and credentials, never wildcard origins. Auth endpoints use bounded per-instance rate limits; there is no claim of shared multi-instance rate limiting.

Important APIs: `/api/v1/auth/{register,login,refresh,logout,csrf,me,profile,change-password,forgot-password,reset-password,activate-staff}`, `/api/v1/users`, `/api/v1/users/{id}/{roles,permissions,status}`, `/api/v1/admin/staff`, `/api/v1/roles`, `/api/v1/permissions`, `/api/v1/audit-logs`, and role-scoped `/api/v1/dashboards/{admin,staff,visitor}`. See generated Swagger at `http://127.0.0.1:8180/swagger-ui/index.html` in dev. No operational/AI feature is implied by authentication completion.
