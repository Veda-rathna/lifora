# Google sign-in and Google Calendar connect (native)

## What the server has today (read from `api/google/[action].ts`, `api/_lib/auth.ts`)
- **No Google sign-in exists on the website.** `Login.tsx` has only email and password. The server has no `/api/auth/google*`.
  So "Continue with Google" cannot work against today's server. The app code is written and tested, but the button is hidden
  by `GoogleAuth.SIGN_IN_ENABLED = false` until the server change below is deployed.
- **Google Calendar connect** is `GET /api/google/connect` (needs the `remember_session` cookie) which 302s to Google; Google returns to
  `GET /api/google/callback`, which checks the same cookie again and 302s to `/?tab=settings&google=connected|cancelled|failed|not-configured`.
  The system browser does not have the app's cookie (the app keeps it in its own cookie jar), and the redirect target is always the website.
  So the app cannot connect Google Calendar today either. A WebView is not allowed.

## Design (smallest change, no cookie sharing)
All return links use the custom scheme `lifora://` (declared in the manifest; no website file needed). A verified App Link
(`https://<host>/...` plus `/.well-known/assetlinks.json`) can replace it later without app changes except the manifest.

### A. Connect Google Calendar (signed-in person)
1. App: `POST /api/google/connect-link` with its cookie. **New.** Server answers `{ "ticket": signValue({ u: userId, k: "gconnect", e: now + 2 min }) }`.
2. App opens `GET {base}/api/google/connect?app=1&ticket=<ticket>` in the system browser (ACTION_VIEW).
3. Server `connect`: if `ticket` is present, `verifySigned` it (k = gconnect, not expired) and use its `u` instead of `requireUser`.
   The OAuth `state` becomes `signValue({ u, e, app: true })`.
4. Server `callback`: if `state.app` is true, skip the cookie check (the signed state already names the user and expires in 10 min) and redirect to
   `lifora://google?result=connected|cancelled|failed|not-configured` instead of `/?tab=settings&google=...`.
   Without `app`, behaviour is unchanged (web).
5. App: `MainActivity` receives the link, shows the same toast as the web (`GOOGLE_MSG`), opens Settings and reloads the status.

### B. Continue with Google (signed out), with PKCE
1. App makes a random `verifier`, keeps it in private prefs (15 min), opens `GET {base}/api/auth/google/start?challenge=<base64url sha256(verifier)>`.
2. Server `start` (**new**): redirect to Google with scopes `openid email profile`, `redirect_uri = {origin}/api/auth/google/callback` (add it in the Google console),
   `state = signValue({ k: "gsignin", c: challenge, e: now + 10 min })`.
3. Server `callback` (**new**): verify state, exchange the code, read `email`, `email_verified`, `name` from the id token (refuse if not verified).
   Find the user by email or create one (`pass_hash` = `'google$'`, which `verifyPassword` never accepts; make the column nullable if it is NOT NULL).
   Redirect to `lifora://auth?code=<signValue({ u, c, j: random, e: now + 2 min })>`; on failure `lifora://auth?error=cancelled|failed`.
4. Server `exchange` (**new**): `POST /api/auth/google/exchange { code, verifier }`: verify the signed code, check `sha256(verifier) == c`, accept each `j` once
   (small table or the existing `app_config`), answer `{ user }` with `set-cookie: sessionCookie(u)` exactly like `login.ts`.
5. App: `Session.googleSignedIn` calls exchange; the cookie jar stores the session; the person is signed in. A custom-scheme link can be seen by
   other apps, which is why the code is useless without the verifier that never left the phone.

## App side (done)
`data/GoogleAuth.kt` (browser hand-off, PKCE), `Api.googleConnectTicket / googleSignInExchange`, `Session.googleSignedIn`, `LaunchInbox` +
`domain/Launch.kt` (link parsing), `Root` (takes the sign-in return), `AppController.handleLaunch` (toast, Settings, status reload).
Tests: `GoogleApiTest`, `PkceTest`, `LaunchTest`, `LaunchIntentTest`.

## To switch on
Deploy the server changes, add the redirect URI in Google Cloud, set `GoogleAuth.SIGN_IN_ENABLED = true`. Calendar connect needs only A.
