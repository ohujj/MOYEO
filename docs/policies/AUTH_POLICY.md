# Authentication Policy

> Purpose: Canonical policy for Moyeo service identity, login identities, JWT,
> CORS, and authentication-related security boundaries.

## Identity Model

AUTH-001: Production authentication is social-login only. Service identity and
social provider identity remain separated through `User` and `SocialAccount`.

- Keep `User` as the service user identity.
- Do not provide a general login ID/password signup or login API.
- Keep social provider identities in `SocialAccount` using
  `provider + providerUserId`.
- `providerUserId` is the provider-issued user identifier, not CI/DI.
- Never merge users automatically by email. Different providers create separate
  users unless an already authenticated user explicitly links another provider
  through a future account-linking feature.
- Do not store CI/DI unless a separate human decision, consent policy, and
  security policy are documented.

## Social Login

AUTH-003: The frontend receives the provider callback and sends the one-time
authorization code to the backend. The backend exchanges and verifies the code,
then issues a Moyeo Access JWT.

- Apple login uses `POST /api/auth/apple` with `{ "code": "...", "nonce": "..." }`.
- The frontend Apple callback uses GET and does not request Apple name or email
  scopes.
- Identify Apple users only by Apple's verified `sub` claim.
- The backend must verify the Apple identity token signature, issuer, audience,
  expiration, subject, and nonce.
- Keep the exact Apple redirect URI set in server environment configuration.
  The API may accept only the fixed `redirectTarget` values `dev` or `prod` and
  the server maps that value to a registered URI. Do not accept a redirect URI
  string from the API request. Apple `local` is unsupported.
- Treat an invalid, expired, or already-used authorization code as
  `401 SOCIAL_LOGIN_FAILED`.
- Treat an Apple timeout, service failure, or provider response indicating
  invalid server credentials or configuration as
  `503 SOCIAL_LOGIN_UNAVAILABLE`.
- Treat a successful Apple token-exchange response with an empty body or
  a missing, null, or blank `id_token` as `503 SOCIAL_LOGIN_UNAVAILABLE`
  for both web and native login.
- Treat an Apple JWKS response with an empty key list as
  `503 SOCIAL_LOGIN_UNAVAILABLE` and do not store it in the key cache.
  If a non-empty refreshed key set does not contain the token key ID, retain
  `401 SOCIAL_LOGIN_FAILED`. Apply this to both web and native login.
- Require an Apple refresh token in every successful authorization-code
  exchange. Encrypt it with the server-only AES-256-GCM key before persistence,
  bind the ciphertext to the verified Apple `sub`, and replace the stored
  ciphertext on each successful Apple login.
- Never persist or log an Apple provider token in plaintext. Keep
  `APPLE_REFRESH_TOKEN_ENCRYPTION_KEY_BASE64` separate from the database and
  other Apple credentials.
- Native Apple SDK login uses `POST /api/auth/apple/native` with
  `{ "identityToken": "...", "authorizationCode": "...", "nonce": "..." }`.
  The frontend generates a new nonce for each native login attempt and passes
  it to the SDK. The backend verifies both the SDK-provided identity token and
  the identity token returned by authorization-code exchange against the native
  App ID audience and the nonce. Their verified `sub` claims must match before
  the exchanged refresh token is encrypted and persisted. The native exchange
  uses the server-configured native App ID and client secret without a redirect
  URI. Keep `POST /api/auth/apple` unchanged for browser login and native-SDK
  fallback.
- Persist which Apple client issued each stored refresh token. On account
  withdrawal, revoke that token with the same client ID and client secret used
  for its authorization request. Existing rows without this value are treated as
  web-issued tokens for backward compatibility.
- Kakao login uses `POST /api/auth/kakao` with `{ "code": "..." }`.
- The frontend must generate a unique `state` for each Kakao login request and
  verify that the callback returns the same value before sending the code to the
  backend.
- Keep Kakao OpenID Connect disabled for the current flow. The backend exchanges
  the code using the server-configured REST API key, client secret, and exact
  redirect URI, then identifies the user only by the Kakao user-information
  response `id`. The API may accept only the fixed `redirectTarget` values
  `local`, `dev`, or `prod`; the server maps the value to its registered URI and
  never accepts a redirect URI string from the API request.
- Do not request or store Kakao profile, email, CI, phone number, or other
  additional consent information for the current login flow.
- Native Kakao SDK login uses `POST /api/auth/kakao/native` with
  `{ "accessToken": "..." }`. The backend verifies this provider-issued
  access token only by retrieving the Kakao user-information response `id`,
  then issues a Moyeo Access JWT with the same `SocialAccount` identity model.
  It does not accept `redirectTarget`, `state`, or a redirect URI for this
  non-redirecting flow. Keep `POST /api/auth/kakao` unchanged for browser
  login, Vercel preview, and an unavailable native-SDK fallback.
- A user-cancelled native SDK login does not call this API and does not trigger
  the browser fallback. The frontend may use the browser flow only when the
  native SDK or WebView bridge is unavailable before authentication completes.
- Treat an invalid, expired, or already-used Kakao authorization code, or an
  invalid Kakao access token response, including an invalid native SDK access
  token, as `401 SOCIAL_LOGIN_FAILED`.
- Treat a Kakao timeout, service failure, malformed provider response, or
  invalid server credentials/configuration as
  `503 SOCIAL_LOGIN_UNAVAILABLE`.
- Do not store Kakao access or refresh tokens after the login request completes.
- TODO(POLICY_UNDEFINED): Decide how provider-initiated Kakao unlink events are
  handled before public launch. Moyeo-initiated account withdrawal remains
  governed by AUTH-005.
- Do not expose provider error bodies, tokens, keys, or internal verification
  details to clients.

## Nickname Onboarding

AUTH-004: A verified social identity is registered immediately, before nickname
entry.

- On the first successful social login, create `User` and `SocialAccount`
  immediately with `users.nickname = null`, and issue an Access JWT.
- `nickname != null` is the single source of truth for onboarding completion.
  Do not add a separate `is_onboarded` column.
- Authentication responses return both nullable `nickname` and derived
  `onboardingCompleted`.
- A user whose onboarding is incomplete may call only `GET /api/auth/me` and
  the first-nickname registration API among member-authenticated APIs.
- Other member-authenticated APIs return `403 ONBOARDING_REQUIRED` until the
  nickname is registered. Guest and invite-code flows remain unchanged.
- Public invite-code meeting lookup may optionally resolve a valid Access JWT,
  including for an onboarding-incomplete user, only to return the current
  member's participation status. It does not grant member-join or other
  member-authenticated permissions before nickname registration.
- `PUT /api/users/me/onboarding` registers the initial nickname.
- A nickname consists of 2 to 10 Korean Hangul syllables or English letters;
  whitespace, numbers, and special characters are not allowed.
- Repeating that request with the same nickname is idempotent and returns
  success. A different nickname after completion returns
  `409 ONBOARDING_ALREADY_COMPLETED`.
- Do not delete a user merely because nickname onboarding was abandoned.
  A later social login resumes the same user.
- `PATCH /api/users/me/nickname` changes the completed user's default nickname
  using the same validation rule. It does not change existing meeting-scoped
  host/member participant nicknames.
- Members may select one built-in profile color: `GRAY`, `RED`, `PURPLE`, or
  `ORANGE`. New users default to `GRAY`.
- `PATCH /api/users/me/profile-color` changes a completed member's selected
  color. The request and response use the enum value, not an arbitrary CSS
  color value.
- `GET /api/users/me` returns a completed member's nickname, profile, and
  saved departure-place list for the My Page screen. It duplicates the same
  saved-place data available from `GET /api/me/places`; feedback history is not
  included.
- Authentication and current-user responses continue to expose the color profile
  as `{ "type": "COLOR", "color": "..." }`.
- A member with completed onboarding may set their own single profile photo
  with `PUT /api/users/me/profile-image`. The multipart request contains exactly
  one `image` file. Initial registration and replacement both return `204`
  after the database commits the new reference.
- `GET /api/users/me/profile-image` returns the authenticated member's photo as
  JPEG with `Cache-Control: private, no-store`. A missing photo returns `404
  MEMBER_PROFILE_IMAGE_NOT_FOUND`; a storage failure returns `503
  MEMBER_PROFILE_IMAGE_UNAVAILABLE`. Both operations resolve the member from
  the Bearer token. The client can fetch the photo again after saving or after
  an upload whose outcome is uncertain.
- Initial upload limits reuse the server's existing image processing budget:
  JPEG or PNG input, 10 MiB, 8,000 pixels per side, and 13,000,000 pixels total.
  The server stores a resized JPEG derivative and discards the original.

## Access JWT

- Use an Access JWT for successful social login and protected API
  authentication.
- Validate Access JWT format, signature, required headers and claims, expiration,
  and required JWT configuration at startup.
- Newly issued production Access JWTs expire 30 days after their `iat`. Changing
  this issuance setting does not alter an already-issued JWT; each token remains
  valid only until the `exp` value embedded and signed at issuance.
- Successful social login also returns an opaque service Refresh Token. Store
  only its SHA-256 hash server-side; never log a presented Refresh Token.
- A Refresh Token is valid for 30 days after its latest successful use. The
  refresh API replaces it with a new token and issues a new Access JWT.
- Each newly issued production Access JWT contains the current device's opaque
  session identifier. Every authenticated request confirms that this session is
  still active.
- `POST /api/auth/logout` invalidates the presented Refresh Token and its
  session identifier, immediately ending Access JWT use on only the current
  device. Multiple devices may hold independent Refresh Tokens and remain
  logged in.
- A missing, expired, or invalidated Refresh Token returns
  `401 AUTHENTICATION_REQUIRED`; clients move to login without a separate
  expiry notice.
- Guest meeting participation does not issue an Access JWT or a guest JWT.
- `PATCH /api/meetings/{meetingId}` requires a valid Access JWT, completed
  nickname onboarding, and ownership of the meeting.
- Until guest re-entry authentication is defined, guest leave is an explicit MVP
  exception: `DELETE /api/meetings/invitations/{inviteCode}/guests/{nickname}`
  identifies the guest by the invite code and guest nickname without a password
  or token. Anyone with the invite code can request removal of a named guest;
  replace this with guest-bound authentication when the policy is expanded.
- Guest participation-response retrieval and modification are the same temporary
  MVP exception: `GET /api/meetings/invitations/{inviteCode}/guests/{nickname}/participation`
  and `PATCH /api/meetings/invitations/{inviteCode}/guests/{nickname}/participation/*`
  identify a guest by invite code and nickname without a password or token.
  Anyone with the invite code can read or modify a named guest's response;
  replace this with guest-bound authentication when the policy is expanded.
- Store real JWT secrets through environment variables in dev/prod.
- The unified departure place search API accepts either a valid Access JWT or,
  only when the `Authorization` header is absent, a valid meeting invite code.
- A present but invalid `Authorization` header returns
  `AUTHENTICATION_REQUIRED` and must not fall back to invite-code access.
- When a valid Access JWT and invite code are both present, member authentication
  takes precedence and the invite code is ignored.
- Invite-code access rejects an unknown invite code before calling the external
  search provider. It does not create or authenticate a guest participant.
- Member saved-place create, list, rename, and delete APIs require a valid Access
  JWT and do not accept meeting invite-code access.

## Account Withdrawal

AUTH-005: An authenticated service user may withdraw through
`DELETE /api/users/me`, including while nickname onboarding is incomplete.

- The withdrawal request requires only the current Moyeo Access JWT and has no
  request body. The backend derives the provider and provider identity from the
  stored `SocialAccount`; it does not trust client-supplied provider data.
- Kakao withdrawal commits local account/data cleanup and a durable
  `kakao_unlink_tasks` row in the same transaction before calling Kakao.
  The task retains only the old service user ID, Kakao user ID, and retry
  metadata; do not persist provider tokens. A failure to store the task rolls
  back local withdrawal without calling Kakao.
- After that commit, attempt Kakao disconnection once. Delete the task only
  after a matching success ID or an already-disconnected response. Return
  `204 No Content` only after task deletion commits. Failure, timeout, or
  failure to confirm task deletion returns `202 Accepted` without a body;
  local withdrawal stays committed and the task remains retryable.
- A single existing-app scheduler processes small due batches sequentially.
  Immediate and scheduled attempts use the same task-row lock and recheck the
  due time to avoid overlapping calls. Back off transient/repeated failures;
  retain long-failing tasks and emit operator-review logs rather than dropping
  tasks or silently releasing the re-registration restriction.
- Until task deletion commits, reject creation of a new Moyeo account/session
  for that Kakao identity with `409 SOCIAL_DISCONNECTION_PENDING`. Check again
  with a locking/current read in the registration transaction. Do not cancel
  pending cleanup to allow re-registration. After completion, a fresh Kakao
  authentication may create a new user; never restore withdrawn data. This is
  a Moyeo membership gate, not a guarantee that the Kakao authorization page
  cannot reconnect the provider account.
- For a new Kakao membership, revalidate the provider token and its ID after
  the registration task gate and before committing the new user. If cleanup
  invalidated the token after the first provider lookup, roll back registration
  and require fresh authentication. This extra provider lookup runs only for
  new registration, within its small transaction; normal existing-member login
  keeps the single external user lookup.
- Both 204 and 202 end the Moyeo session. The frontend clears its session for
  either response. The existing generic success flow is compatible; a separate
  pending-cleanup message is a UX follow-up, not a backend rollout prerequisite.
  Re-registration is user-initiated after cleanup, not an automatically queued
  signup. No withdrawal-status API using a withdrawn user's JWT is added.
- Apple withdrawal commits local account/data cleanup and an `apple_revoke_tasks`
  row together before calling Apple. Keep only the original user ID, verified
  Apple subject, encrypted refresh token, issuing WEB/NATIVE client, and retry
  metadata. Task storage failure rolls back local withdrawal without calling Apple.
- After commit, attempt Apple revocation once. Confirmed success and committed
  task deletion return 204; provider failure, timeout, or completion-record
  failure return 202 with no body, leaving local withdrawal complete.
  Delete the task and its encrypted token only after successful revocation.
- Apple uses the same bounded single-app scheduler, backoff, and task-row
  serialization as Kakao. Pending tasks reject Apple account/session creation
  with `409 SOCIAL_DISCONNECTION_PENDING`; new registration rechecks the pending
  task with a locking read. Existing Apple login locks the active user row
  against withdrawal, as Kakao does.
- Before committing a new Apple registration, validate the original refresh
  token with its issuing client using `grant_type=refresh_token`. This covers
  cleanup completing between code exchange and registration. Do not reuse the
  one-time code or replace the saved refresh token with a refresh-validation
  response. Existing-member login does not make this extra external request.
- For Apple, decrypt the stored refresh token using the server-only encryption
  key and verified stored `providerUserId` as authenticated context, then revoke
  that refresh token through Apple's revoke endpoint. Do not require a new Apple
  authorization code or nonce at withdrawal time.
- If an existing Apple account has no stored encrypted refresh token, return
  `503 SOCIAL_LOGIN_UNAVAILABLE` and leave the local account unchanged. Its next
  successful Apple login stores a fresh encrypted refresh token, after which
  immediate withdrawal is available.
- Require a non-null, non-blank encrypted refresh token for Apple social-account
  creation and token updates. Member login, registration and concurrent-login
  recovery services reject a missing/blank Apple token as
  `503 SOCIAL_LOGIN_UNAVAILABLE` before account writes. Member login and
  concurrent-login recovery check the pending-task 409 gate first; direct
  registration validates the token before starting account writes. Enforce
  the Apple-only condition again in the entity
  and `ck_social_accounts_apple_refresh_token` database CHECK. The shared token
  column remains nullable because Kakao does not store a refresh token.
- Retain the defensive pre-withdrawal 503 for legacy/inconsistent Apple rows
  without a token. A decryption failure after task creation retains the task,
  202 response and 409 gate for operator review; restore the correct encryption
  key or repair the credential before retrying. Do not drop the task, claim
  completed provider cleanup, or introduce a manual-revocation fallback in this change.
- For Kakao, call the Unlink API with the server-owned Admin Key and the stored
  Kakao service user ID as `target_id`. Require the success response ID to match
  that stored ID. Do not require a new Kakao authorization code or persist a
  Kakao provider token.
- Apple and Kakao failures after local commit follow the 202 recovery flow
  above. A provider response confirming prior disconnection is successful.
  Apple revoke returns 200 even when that token was already invalidated.
- Only the two fixed local/dev test users may withdraw without a
  `SocialAccount` and provider disconnection. An active user without exactly
  one `SocialAccount` in any other case is an internal data-integrity failure
  and returns `500 COMMON_INTERNAL_SERVER_ERROR` without completing withdrawal.
- Withdrawal returns 204 only after provider disconnection and local
  withdrawal complete, or 202 for committed Apple/Kakao withdrawal with outstanding
  provider cleanup. Both responses have no body. An unknown local DB commit
  result must not be reported as confirmed completion.
- Mark the service user as withdrawn with `users.deleted_at` and clear the
  service-level nickname. Keep the `User` row only because participation records
  in meetings hosted by other users must retain a stable withdrawn-user
  reference.
- Remove the user's Refresh Tokens, social-account links, saved places, submitted feedback, and
  member departure place search history. Removing the social-account link
  allows a later social login with the same provider identity to register a new
  service user.
- Serialize withdrawal with meeting creation, member meeting join/leave,
  authenticated host/member participation-response updates, meeting-scoped
  nickname updates, host meeting deletion, saved-place
  create/rename/delete, and member search-history writes by locking the active
  `User` row first. When one of these flows also requires another row lock, keep
  the order `User` first, followed by the affected resource, to avoid opposite
  lock ordering.
- Every authenticated request resolves the JWT subject against an active
  `User`. After withdrawal commits, previously issued Access JWTs for the old
  user return `401 AUTHENTICATION_REQUIRED`. Delete all Refresh Tokens in the
  same withdrawal transaction so every device loses its ability to renew a
  session immediately; Redis is not required.
- Delete every meeting hosted by the withdrawing user, including its
  participants, schedule candidates and availabilities, meeting-linked departure
  search history, and stored cover image.
- Store a durable cover-cleanup task in the withdrawal transaction before
  deleting a hosted meeting. Attempt S3 deletion immediately after commit and
  retain failed tasks for scheduled retry so a transient failure or process
  restart does not lose the cleanup target.
- Clear the member's profile photo reference and record its object deletion in
  the same withdrawal transaction. Photo replacement uses the same active-user
  row lock. Attempt deletion after commit and retry remaining photo cleanup
  asynchronously. The existing withdrawal response tracks social cleanup.
- In meetings hosted by other users, hard-delete every participant row linked to
  the withdrawing user, including schedule availability and the departure
  snapshot stored on that row. The user no longer appears in participant lists,
  counts, schedule aggregation, or place calculations. Decrease the meeting
  capacity by one down to a minimum of one, so withdrawal does not create a
  joinable vacancy. If the meeting was full, delete its actual-travel-time
  recommendation snapshot in the same transaction.

## Development Test Accounts

AUTH-002: The `local` and `dev` profiles may seed a fixed, idempotent pair of
direct `User` records to support frontend development. They are not general
login accounts, do not have passwords, and this initialization must not run in
the `prod` profile.

- The test-account token endpoint is available only when the `local` or `dev`
  profile is active.
- It may issue Access JWTs without a password only for the two fixed test
  accounts (`슈퍼토큰유저` and `개발 사용자 2`), and returns both accounts in one response. These deterministic test
  tokens have a fixed `iat` of `2026-01-01T00:00:00Z` and expire on
  `2099-01-01T00:00:00Z`, so the same account and unchanged JWT secret produce
  the same token after a development-server restart.
- The endpoint is a temporary development convenience and must not be used as
  a production authentication mechanism.

## CORS

- Configure CORS with explicit frontend origins and update them when frontend
  deployment URLs are decided.
- The dev and production profiles allow `https://www.moyeo.app` by default.
- The dev profile also allows Vercel PR Preview origins matching
  `https://moyeo-*-hyeonjirohs-projects.vercel.app`.
- The dev and production profiles allow HTTP frontend origins on port 3000 from
  the private `192.168.26.*` and `192.168.219.*` networks for local-device
  development.
- Expose the `X-Trace-Id` response header so browser clients can correlate an
  API response with server logs.
- If `CORS_ALLOWED_ORIGINS` exists in the runtime environment, it overrides the
  profile default origins in `application-dev.yml` or `application-prod.yml`.
