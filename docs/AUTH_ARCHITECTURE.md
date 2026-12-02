# Closed VITAFLOW access

Only Google OAuth through Supabase with PKCE. No guest or password entry. Use project URL and sb_publishable_ key in GitHub Actions repository variables SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY. Never use secret/service_role keys. Enable Google provider in Supabase; disable other providers (including email), enable new signups. Google Cloud OAuth Web application callback: https://PROJECT.supabase.co/auth/v1/callback. In Supabase Auth URL Configuration add exact redirect com.deadrater.vitaflow.lab://auth/callback. Run supabase/001_access.sql in SQL Editor before signing in. The client requests access and gets pending. For first administrator, after signing in once and seeing pending, run SQL (replace email with exact Google account; verify the row and UUID first):

```sql
select user_id,email,status,is_admin from vitaflow_private.access;
update vitaflow_private.access set status='approved',is_admin=true,changed_at=now() where user_id='YOUR_VERIFIED_UUID'::uuid;
```

Subsequent approvals and revocations from Settings → User administration, protected by server-side role checks, no direct table grants. Only privileged SQL can set is_admin, admin accounts protected from client mutations. User credentials and status only in Supabase; no diary/health/image upload. Android Keystore AES-GCM encrypts tokens and pending verifier; checks every 60s while app is alive, lock on verification failure, internet needed for gate. A modified public APK can bypass local UI; server RPCs still enforce authorization. Account-specific SQLite files; old pre-auth diary preserved separately and not automatically assigned. Health Connect data are Android profile scoped; no new local health cache. No cloud sync. Google Cloud consent testing restrictions may require adding test users or publishing consent screen. No live project verification until configuration supplied. Product visual redesign remains separate.

CI builds unconfigured APK for compilation checks but skips signed release publication when either Supabase repository variable is absent. The login gate also exposes the update checker so a locked-out client can install fixes.
