# Connector Protocol

## Purpose

Keep application integrations replaceable.

## Connector manifest

A connector declares:
- connector ID;
- version;
- supported platforms;
- discovery method;
- capabilities;
- permission scopes;
- authentication method;
- risk classes;
- verification methods;
- recovery strategy.

## Lifecycle

Discover -> Select -> Consent -> Configure -> Test -> Available -> Execute -> Verify -> Revoke.

## Capability examples

Read, search, navigate, type, click, upload, download, add, edit, delete, send, account settings.

## Connector trust

Installation does not equal trusted authority.

Connector must pass:
- package/source verification;
- capability validation;
- permission checks.

## OS bridge

Use native/official APIs where useful or supported screen/accessibility automation when appropriate.

No OS security bypass.

## Failure

Connector errors create durable state and do not silently execute fallback actions outside permission scope.


## Credential and project boundaries

A saved connector is a credential boundary, not merely a URL shortcut.

- A request using a saved connector must remain on the exact configured scheme, host, and port. Absolute URLs to another origin are rejected even when they are public HTTPS URLs.
- Connector dispatch checks that the connector is enabled and belongs to the active project.
- Authenticated connectors fail closed when their Keystore secret is missing; credentials are never silently downgraded to an unauthenticated request.
- Redirects remain disabled. A cross-origin redirect is not followed.
- Request payload, connector permissions, LOCAL-ONLY policy, and endpoint SSRF policy are independently enforced.
- Telegram bot, Slack webhook, and Discord webhook path tokens use a dedicated Keystore-backed credential type. Workspace metadata stores only a fixed path placeholder; the token is inserted into the HTTPS URL only in memory for dispatch.
- Older saved Telegram/Slack/Discord endpoint paths are normalized on startup and moved into Android Keystore. A migration is retained only after a read-back verifies the stored secret; a failed verification leaves the connector disabled.
- Workspace backups redact legacy path credentials and disable connectors that require Keystore secrets. Imported connectors remain disabled until the owner recreates/re-enters the credential; Android Keystore keys are never exported.
- Connector request bodies are limited to 512 KiB and response bodies are bounded before allocation. MCP responses are limited to 256 KiB and A2A Agent Cards to 128 KiB. Redirects remain disabled.
- Authenticated connector credentials (including URL-path, bearer, API-key, query-param and Basic auth) are redacted from response bodies, extracted values, response-header values and transport errors. Common credential-bearing response headers are not exposed to the UI.


## OAuth 2.0 public-client flows and token handling

The provider-neutral OAuth foundation includes Authorization Code + PKCE (S256), public-client token exchange, refresh-token request construction, bounded token-response parsing, and a Keystore-only token vault adapter.

- Native Android OAuth clients are public clients. Ritav never accepts or sends an embedded client secret.
- Token endpoints must be public HTTPS endpoints; HTTP, URL credentials, query/fragment parameters, private/loopback and metadata destinations are rejected by the TLS/SSRF policy.
- Token endpoint redirects are disabled. Responses are bounded to 64 KiB before parsing, and unsuccessful HTTP response bodies are not exposed to the UI.
- Only Bearer token responses are accepted. Access and refresh token string representations are redacted.
- Access and refresh tokens are written through Android Keystore and immediately read back for verification. Token values are not added to Room, connector metadata or workspace exports.
- Refresh responses may omit a replacement refresh token. During ordinary refresh, callers retain the old Keystore value unless the provider returns a rotated token; persist a rotated token before discarding the prior one. A new user-authorized grant is different: it replaces the previous grant and clears an old refresh token when the new grant does not include one.
- Expiry and granted scopes are returned as non-secret metadata. Known provider errors (`invalid_grant`, `invalid_refresh_token`, `bad_refresh_token`, `token_revoked`, `revoked_token`, `token_expired`) become a fixed reauthorization-required result; provider response bodies and arbitrary error descriptions are not exposed. Other refresh failures remain retryable and are not treated as revoked consent.
- Missing access-token expiry metadata is treated as unknown, not as proof that the token is still valid. GitHub, Slack, GitLab and Microsoft Graph resolvers attempt demand-driven refresh before use; if no usable refresh credential exists, a current access token is used only when its expiry is known and still in the future. Unknown or expired tokens fail with a reauthorization-required result rather than being sent as bearer credentials.
- All four resolvers account for time spent waiting on the per-connector refresh mutex with a monotonic clock before evaluating freshly read Keystore metadata. This prevents a queued request from applying an old request-start timestamp to a token just rotated by the preceding request.
- The Integrations Hub provides in-place reauthorization for GitHub, Slack, GitLab and Microsoft Graph. It preserves the original connector ID and project association and stores the new grant only after Keystore read-back verification. PKCE verifier/callback state and device-code authorization state remain transient in the UI. Local deletion removes stored credentials; remote revocation remains provider-specific and must never be claimed without verified or explicitly user-confirmed action.
- Before replacing an existing grant, Ritav snapshots the access token, refresh token and both expiry metadata values in process memory. If the Keystore write fails or the workspace rejects the in-place update because the project/connector changed, Ritav restores and read-back-verifies the prior Keystore values instead of wiping the existing grant. Restoration attempts all four values and fails visibly if any cannot be verified. The registered public-client ID must remain the same during in-place reauthorization; changing OAuth applications requires disconnecting and adding a separate connector. Snapshot values are redacted from diagnostics and are never serialized.
- Before saving any new mobile OAuth grant, Ritav resolves the signed-in account from a fixed read-only provider endpoint: GitHub `GET https://api.github.com/user`, Slack `POST https://slack.com/api/auth.test`, GitLab `GET https://gitlab.com/api/v4/user`, or Microsoft Graph `GET https://graph.microsoft.com/v1.0/me?$select=id`. Requests use the freshly authorized Bearer token, disable redirects and cap response bodies at 16 KiB. Slack identity binds both `user_id` and `team_id` (or `enterprise_id` when the response is organization-scoped). GitLab consent must include `read_user` so the current-user endpoint can establish the signed-in identity; Ritav refuses GitLab grants that omit it.
- The provider identity is canonicalized into a versioned SHA-256 fingerprint and stored only as an encrypted Android Keystore value under a connector-specific opaque key. It is included in the in-memory rollback snapshot but never added to `SavedIntegrationConnector`, workspace JSON, exports, chat, agent context or diagnostics. Raw user IDs, workspace IDs, usernames and email addresses are not persisted as account-binding fields. In-place reauthorization must produce the same fingerprint before any replacement Keystore write. A different account is rejected while preserving the old connector and credentials; the owner must add that account as a separate connector.
- Older connectors without a stored fingerprint are pinned on first reauthorization only after Ritav resolves the existing account using its current Keystore grant and compares it with the newly authorized account. If the old grant cannot identify the previous account (for example, it has been revoked and cannot refresh), in-place replacement is refused rather than guessing; the newly authorized account can be added as a separate connector.

The supported consent integrations are GitHub Device Flow, Slack public-client PKCE, GitLab.com public-client PKCE and Microsoft Graph Device Code. More provider consent flows, provider-specific revocation, and end-to-end provider/browser/device recovery tests remain required. Automatic refresh is demand-driven before a connector request, never a background schedule. Never let an agent or model choose or alter the token endpoint.

## GitHub OAuth Device Flow

Ritav includes transport and protocol-state handling for GitHub's OAuth Device Authorization Grant.

- The owner must register their own GitHub OAuth App and enable Device Flow in its settings. Ritav does not ship a shared client ID.
- The owner enters the public client ID. The fixed endpoints are `https://github.com/login/device/code`, `https://github.com/login/oauth/access_token`, and the only accepted verification URL is `https://github.com/login/device`.
- The initial scope selection is limited to `read:user` and `offline_access`. Additional scopes are explicit owner selections; `repo` is broad private-repository access and should not be requested unless required.
- Device codes are kept only in the authorization worker and are redacted from diagnostic string output. User codes are intended for the owner to enter at GitHub's official verification page.
- Polling respects GitHub's server interval and increases the interval after `slow_down`; cancellation, denial and expiry stop the flow.
- The access-token response is parsed through the bounded token parser, and granted scope parsing accepts GitHub's comma-separated scope format. Refresh requests use the fixed token endpoint with the device grant's client ID and refresh token, without an app secret. Refresh-token expiry is retained as non-secret metadata. When a provider rotates the refresh token, the new token is verified in Android Keystore before the previous value is discarded; a failed write attempts to restore the previous pair.

Device Flow has a user-code phishing risk and is not the default recommendation for applications with a suitable Authorization Code + PKCE redirect. The user must see the GitHub brand, official verification URL and exact requested scopes before authorization. The Integrations Hub now accepts an owner-supplied public Client ID, lets the owner select scopes, displays the user code, opens the fixed official verification page on explicit tap, and starts polling only after the owner taps the approval confirmation. On success, a new authorization creates a GitHub connector; reauthorization updates the selected existing GitHub connector in place without creating a duplicate. Access/refresh tokens and expiry metadata are stored only in Android Keystore. Before an outbound GitHub connector request, the dispatcher automatically refreshes an access token when it is within 60 seconds of expiry. Refresh requests are serialized per connector so concurrent API calls cannot race a rotating refresh token. This is demand-driven, not a background job: no refresh network request is made unless an API request is being dispatched. The manual refresh action remains available. For remote revocation, Ritav opens GitHub's official client-specific Authorized OAuth Apps page (https://github.com/settings/connections/applications/:client_id). The account owner must revoke Ritav there; after returning, the owner explicitly confirms the action in Ritav, which then wipes the local access/refresh tokens and expiry metadata and removes the connector. Ritav cannot independently verify the remote UI action, so its audit labels this as user-confirmed rather than provider-verified. Ordinary local connector deletion wipes local credentials only and does not revoke GitHub authorization. This Android public client does not embed a confidential OAuth app secret to automate the app-owner revocation API. End-to-end provider tests remain required.

Official references:
- https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps
- https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/best-practices-for-creating-an-oauth-app
- https://docs.github.com/en/apps/oauth-apps/using-oauth-apps/reviewing-your-authorized-oauth-apps

## Microsoft Graph OAuth Device Code (public client)

Ritav supports Microsoft Graph delegated user access through Microsoft's Device Authorization Grant. The owner registers a Microsoft Entra application for a public/native client, enables the device-code public-client flow, and supplies only the Application (client) ID. Ritav does not embed or send a client secret. Microsoft recommends MSAL when practical; this slice implements the documented HTTP protocol directly to reuse Ritav's bounded transport and Keystore vault, and is not an MSAL integration.

- Requests use only the fixed public-cloud `common` tenant endpoints: `https://login.microsoftonline.com/common/oauth2/v2.0/devicecode` and `https://login.microsoftonline.com/common/oauth2/v2.0/token`. The only accepted verification URL is `https://microsoft.com/devicelogin`; returned URLs are never opened unless they match this fixed value.
- The initial delegated permission is `User.Read`, plus `offline_access` to request refresh credentials. No Mail, Files, Calendar, Teams or Chat scopes are requested. The current flow is intentionally limited to the authenticated user's profile and `GET /me`; broader Graph permissions require a separate least-privilege feature review.
- Ritav displays Microsoft's one-time user code and opens the fixed verification page only after the owner taps the button. Polling starts only after a separate **I've Approved on Microsoft — Connect** action. Personal Microsoft accounts using the `common` tenant may be asked to sign in again after entering the code; Microsoft documents this as expected behavior. Device codes remain in the authorization worker and are redacted from diagnostic string output; cancellation, denial, invalid code, slow-down and expiry are handled without exposing provider response bodies.
- Token responses are bounded and must include a Bearer access token, expiry, a refresh token and the delegated `User.Read` scope before a connector is saved. Access/refresh credentials and expiry metadata are stored only through the Android Keystore vault.
- The Microsoft Graph connector uses a per-connector refresh lock. Before an API request, an access token within 60 seconds of expiry is refreshed using the fixed token endpoint; rotated refresh credentials are verified in Keystore before the prior value is discarded. This is demand-driven, never a background job. A revoked/invalid grant requires owner reauthorization.
- A new grant updates the selected Microsoft Graph connector in place and preserves its connector ID and project association. LOCAL-ONLY projects cannot request or complete the flow. No custom redirect URI or Android callback registration is involved because the device flow uses the owner-entered code.
- The Integrations Hub exposes one owner-initiated, read-only profile shortcut for this grant: fixed `GET /me?$select=id,displayName,givenName,surname,mail,userPrincipalName,jobTitle,officeLocation,preferredLanguage`. The shortcut is available only for an enabled Microsoft Graph OAuth bearer connector at the official Graph v1.0 origin with a granted `User.Read` scope. The UI applies it as a locked GET request; it accepts no user ID, URL, method or extra OData parameters, and cannot be saved as an agent workflow node.

Official references:
- https://learn.microsoft.com/en-us/entra/identity-platform/v2-oauth2-device-code
- https://learn.microsoft.com/en-us/entra/identity-platform/scopes-oidc#the-offline_access-scope

## Slack OAuth PKCE (mobile public client)

Ritav supports Slack user-token OAuth through Slack's public-client PKCE flow. The owner creates and configures their own Slack app; Ritav embeds no shared client ID or confidential client secret. Existing Slack connectors can be reauthorized in place, retaining their connector ID and project association.

- In the Slack app's OAuth & Permissions settings, enable PKCE, register the exact redirect URI `ai.ritav.agiagent:/oauth/slack`, and place selected permissions under **User Token Scopes**. Enabling PKCE converts the Slack app to a public client and Slack documents this change as one-way.
- A custom-scheme mobile redirect cannot request bot scopes. Ritav sends selected permissions only as `user_scope`.
- Ritav creates fresh S256 PKCE state and verifier values. The browser returns to the exact registered URI; mismatched, duplicate-state, ambiguous, wrong-redirect and denied callbacks are rejected before code exchange.
- The authorization code and verifier are exchanged against Slack's fixed `https://slack.com/api/oauth.v2.access` endpoint. No app secret is sent or saved.
- Slack PKCE installs receive rotating tokens. Access tokens expire after 12 hours and refresh tokens after 30 days. Refresh occurs only when a Slack API request is being dispatched, is serialized per connector, and stores the newly rotated refresh token in Android Keystore before using it.
- The resulting connector uses Slack user-token authorization, not a bot token. It cannot manage bot installation, bot scopes or server-side event subscriptions.
- The owner can send one text message from the Integrations Hub through the fixed `POST /chat.postMessage` method. Ritav requires the exact `chat:write` user scope and accepts only a channel/conversation ID (public `C`, private-group `G`, or direct-message `D` prefix) plus a non-empty message up to 4,000 characters. It uses a JSON body and never accepts a caller-selected URL or HTTP method for this action.
- Every send requires two visible owner actions: **Review message before sending**, then **Send this message** in a confirmation dialog that displays the exact account, conversation ID and text. A message is never sent merely because an agent proposes it, a workflow runs, or a connector is tested. LOCAL-ONLY projects block the request. The response is considered successful only when Slack returns `ok: true`; `ok: false` errors are mapped to fixed safe messages and the raw response is not shown. If the network outcome is ambiguous (no HTTP status, a 5xx response, or an unrecognized success body), Ritav disables immediate retry and asks the owner to check Slack before explicitly reopening the review. It never auto-resends an ambiguous message.
- The connected user must be allowed to access the destination conversation (for example, be a member where required). Ritav does not request `chat:write.public`, impersonation/customization scopes, scheduling, deletion, editing or bulk-send permissions. This is a one-message user action, not a background messaging service.
- The Integrations Hub can call Slack's fixed `auth.revoke` method for the currently resolved access token. Ritav requires Slack's JSON response to contain both `ok: true` and `revoked: true` before it removes the connector and wipes its local access token, refresh token and expiry metadata.
- Slack documents `auth.revoke` under token rotation as revoking a single token without uninstalling the workspace app; the installation remains, and new tokens may still be generated in Slack. The Ritav action is therefore not a full Slack-app uninstall and does not claim to revoke all installation credentials.
- For complete removal, the Integrations Hub opens Slack's fixed Manage Apps page (`https://slack.com/apps/manage`). The owner must open **Installed Apps**, select Ritav, then use **App Details > Configuration > Remove App**. Some workspaces restrict removal to Workspace Owners or app managers. After Slack shows the app removed, the owner separately confirms in Ritav; Ritav records this as owner-confirmed, not provider-verified, and then removes the local connector and wipes access/refresh credentials plus expiry metadata.
- Ordinary local connector deletion remains local-only and does not uninstall the Slack workspace app. Slack's `apps.uninstall` method requires the confidential client secret, so Ritav's Android public client does not call it.

Official references:
- https://docs.slack.dev/authentication/using-pkce/
- https://docs.slack.dev/authentication/using-token-rotation/
- https://docs.slack.dev/reference/methods/oauth.v2.access/
- https://docs.slack.dev/reference/methods/auth.revoke/
- https://docs.slack.dev/reference/methods/chat.postMessage/
- https://docs.slack.dev/reference/scopes/chat.write/

## Telegram Bot API owner-confirmed text messaging

Ritav uses the existing owner-configured Telegram Bot connector. The bot token remains in Android Keystore; the saved connector keeps only the fixed `https://api.telegram.org/bot__RITAV_SECRET_PATH__` placeholder. This increment is a one-message text action, not a bot polling service, webhook receiver or general Telegram client.

- The only dedicated send method is `POST /sendMessage` on the exact official `api.telegram.org` origin. Redirects remain disabled and the stored bot token is inserted into the URL only in memory by the existing URL-path credential dispatcher.
- The Integrations Hub accepts either a canonical, non-zero signed numeric chat ID or a public `@username`, plus 1–4,096 characters of plain text. It does not accept a caller-selected method, URL, parse mode, entities, reply markup, paid broadcast option, file or bulk recipient list.
- Every send requires two visible owner actions: **Review message before sending**, then **Send this message** in a confirmation dialog showing the exact bot account, recipient and message. LOCAL-ONLY projects block the request.
- The connector dispatcher rejects requests targeting Telegram's `sendMessage` unless the request carries the dedicated in-memory owner-confirmation bit, the method is POST, the exact relative path is `/sendMessage`, and the saved connector is an enabled Telegram Bot connector with the official URL-path token template. Generic REST, agent and workflow requests do not set this bit and are denied.
- Only a bounded response with `ok: true` and a positive `result.message_id` is treated as a successful send. Provider error descriptions are not shown; known 400/401/403/429 results map to fixed safe guidance. An unknown receipt, connection loss or 5xx outcome is treated as ambiguous and is not retried automatically; the owner must check Telegram before explicitly reopening the review.
- The bot must already be able to reach the destination: a private user usually needs to start the bot first; groups/channels require the bot to be added and have adequate posting rights. Ritav does not enumerate chats, read message history, poll updates, install webhooks, schedule messages, delete/edit messages or send media/bulk messages in this increment.

Official reference:
- https://core.telegram.org/bots/api#sendmessage

## Discord incoming-webhook owner-confirmed text messaging

Ritav uses one owner-configured Discord Incoming Webhook. Discord webhook URLs are credential-bearing endpoints: the saved connector stores only the fixed https://discord.com/api/webhooks/__RITAV_SECRET_PATH__ placeholder, and the webhook ID/token are held in Android Keystore and expanded only in memory at dispatch.

- The only dedicated outbound action is POST to the saved webhook's exact base path with the fixed wait=true query. Ritav does not accept a caller-provided channel, thread, route, URL, webhook username/avatar override, TTS flag, embed, file, poll, component or arbitrary JSON. Generic Test Live and graph-node actions are disabled for this connector.
- The Integrations Hub accepts 1–2,000 characters of plain text. The request always includes allowed_mentions: { parse: [] }, so the action does not trigger @everyone, role or user mention parsing.
- Every message requires two direct user actions: Review message before sending, then Send this message in a confirmation dialog showing the saved webhook and exact message. LOCAL-ONLY projects block the send. Agent and workflow execution cannot invoke this UI flow.
- The connector dispatcher denies requests targeting Discord webhook endpoints unless the dedicated in-memory owner-confirmation bit is present together with the enabled official Discord webhook connector, fixed POST, blank relative route, exact wait=true query, no custom headers, and the narrowly validated plain-text JSON body. Generic REST, agent and workflow requests do not receive this bit and are rejected.
- Ritav uses Discord's wait=true behavior so a successful response contains the created Message object. Only a bounded response with a valid positive message snowflake is treated as server-confirmed. A connection loss, 5xx or unrecognized receipt is ambiguous and is not retried automatically; the owner must check the destination channel before explicitly reopening the review. A 429 is shown as a rate-limit rejection and is not automatically retried.
- The saved webhook determines the destination channel. Discord's documentation specifies that incoming webhooks can post to their configured channel and that wait=true returns the created message body; the content limit is 2,000 characters. Ritav does not enumerate channels, read message history, create/delete/modify webhooks, send media or schedule/bulk-send messages in this increment.

Official reference:
- https://docs.discord.com/developers/resources/webhook#execute-webhook

## GitLab OAuth PKCE (mobile public client)

Ritav supports GitLab.com OAuth through Authorization Code + PKCE (S256), which GitLab recommends for client applications. Existing GitLab connectors can be reauthorized in place, retaining their connector ID and project association. The owner registers an OAuth application in GitLab and supplies its public Application ID; Ritav never requests or embeds the client secret.

- Register the exact redirect URI `ai.ritav.agiagent:/oauth/gitlab` in the GitLab OAuth application.
- Authorization uses the fixed GitLab.com endpoint `https://gitlab.com/oauth/authorize`; token exchange and refresh use `https://gitlab.com/oauth/token`.
- Ritav sends only owner-selected `scope` values. The default is `read_user read_api`; `read_repository` is optional. This flow never requests the broad read/write `api` scope.
- PKCE S256 state and verifier values are generated for each consent. The exact custom-scheme callback, state, code/error uniqueness and registered redirect are validated before the code is exchanged.
- Slack and GitLab callback handling consumes the matching in-memory PKCE session before suspending for token exchange. Duplicate delivery or replay of the same deep link therefore cannot start a second code exchange; a failed exchange requires a fresh consent flow rather than reusing the consumed authorization code. A malformed or mismatched callback does not consume the pending session, so a later valid provider callback can still be handled.
- Slack and GitLab in-memory PKCE sessions expire after ten minutes. A late callback clears the stale verifier/state and requires a new owner-initiated consent request; the verifier is never persisted to recover an expired session after process loss.
- Access and refresh tokens are written only to Android Keystore and read back for verification. Refresh is demand-driven before expiry, serialized per connector, includes the original registered redirect URI, and persists a rotated refresh token before it replaces the previous value.
- The saved connector uses the GitLab REST API's Bearer authorization header. API calls remain constrained by the connector's configured HTTPS origin, project binding, enabled state and the LOCAL-ONLY guard.
- The Integrations Hub opens GitLab's fixed Authorized applications page (`https://gitlab.com/-/profile/applications`). The owner must locate the OAuth application registered for Ritav under **Authorized applications**, select **Revoke**, and then separately confirm in Ritav. Ritav cannot verify the provider-side change; this confirmation is recorded as owner-confirmed, not provider-verified, and only then removes the local connector and wipes access/refresh tokens plus expiry metadata.
- Ordinary local connector deletion remains local-only and does not revoke the GitLab application grant. GitLab's `/oauth/revoke` endpoint requires the confidential client secret, so Ritav's Android public client does not call it.
- Token exchange, refresh and scope grants still require provider-level end-to-end verification with an OAuth application owned by the user.

Official references:
- https://docs.gitlab.com/api/oauth2/
- https://docs.gitlab.com/api/rest/authentication/
- https://docs.gitlab.com/integration/oauth_provider/

## Slack read-only shortcuts

When an official Slack OAuth user-token connector is selected in the API Console, Ritav offers fixed GET-only shortcuts. The action is available only for `https://slack.com/api`, and each action is enabled only when the connected token's granted scopes contain its exact required scope.

| Shortcut | Endpoint | Required user scope |
|---|---|---|
| Workspace members | `GET /users.list?limit=100` | `users:read` |
| Public channels | `GET /conversations.list?types=public_channel&exclude_archived=true&limit=100` | `channels:read` |
| Recent public-channel messages | `GET /conversations.history?channel={channel_id}&limit=50` | `channels:history` |

The history shortcut accepts only a Slack public-channel ID beginning with `C` and followed by uppercase letters/numbers. It cannot address private groups or direct messages. The users list does not request the separate `users:read.email` scope. The builder returns only a fixed relative path; the user cannot supply a method, origin or arbitrary query parameters. Applying a shortcut locks the console to GET and resets custom headers to `Accept: application/json`; headers, URL and query remain read-only until the owner explicitly switches to Advanced Console.

These shortcuts do not send messages, create/archive channels, join/leave conversations, alter user profiles, read private-group/DM history, or request additional OAuth scopes. A shortcut still remains constrained by the scope the user granted during Slack consent and the user's conversation membership.

Official references:
- https://docs.slack.dev/reference/methods/users.list/
- https://docs.slack.dev/reference/methods/conversations.list/
- https://docs.slack.dev/reference/methods/conversations.history/

## GitHub read-only shortcuts

When a GitHub connector is selected in the API Console, Ritav offers fixed GET-only shortcuts:

| Shortcut | Endpoint shape | Fine-grained token permission |
|---|---|---|
| My repositories | `GET /user/repos?sort=updated&per_page=30` | Metadata: read |
| Repository details | `GET /repos/{owner}/{repo}` | Metadata: read |
| Open issues | `GET /repos/{owner}/{repo}/issues?state=open&per_page=30` | Issues: read |
| Open pull requests | `GET /repos/{owner}/{repo}/pulls?state=open&per_page=30` | Pull requests: read |
| Recent commits | `GET /repos/{owner}/{repo}/commits?per_page=20` | Contents: read |
| Recent workflow runs | `GET /repos/{owner}/{repo}/actions/runs?per_page=20` | Actions: read |
| Workflow run details | `GET /repos/{owner}/{repo}/actions/runs/{run_id}` | Actions: read |
| Workflow run jobs | `GET /repos/{owner}/{repo}/actions/runs/{run_id}/jobs?per_page=30` | Actions: read |
| Workflow run artifacts | `GET /repos/{owner}/{repo}/actions/runs/{run_id}/artifacts?per_page=30` | Actions: read |

The shortcut builder accepts only an `owner/repository` identifier made from validated path characters. It rejects extra path segments, URL encodings, query strings and fragments. Applying a shortcut locks the request to GET and its generated endpoint; the user must explicitly switch to the Advanced Console to compose a custom request. The shortcuts do not create, edit, close, merge or delete repository content. Workflow-run shortcuts return run, job and artifact metadata only; they do not trigger, rerun, approve, cancel, delete workflows or runs, or download artifact contents. The detail shortcut accepts only a positive canonical decimal run ID that fits in a signed 64-bit integer.

GitHub's fine-grained token permission table maps repository metadata, issues, pull requests, commit-list and workflow-run endpoints to the read permissions shown above. Public repositories can be readable without a token; private repository access remains constrained by token repository selection and the listed permission. A read-only shortcut does not guarantee that a token has only read permissions—the owner must configure the credential with least privilege.

Official permission reference: https://docs.github.com/en/rest/authentication/permissions-required-for-fine-grained-personal-access-tokens
## GitLab read-only shortcuts

When an official GitLab.com connector is selected in the API Console, Ritav offers fixed GET-only shortcuts. They require the GitLab API's `read_api` scope/permission and use only `https://gitlab.com/api/v4`.

| Shortcut | Endpoint shape |
|---|---|
| My projects | `GET /projects?membership=true&order_by=last_activity_at&sort=desc&per_page=30` |
| Issues I created | `GET /issues?scope=created_by_me&state=opened&per_page=30` |
| Issues assigned to me | `GET /issues?scope=assigned_to_me&state=opened&per_page=30` |
| Merge requests I created | `GET /merge_requests?scope=created_by_me&state=opened&per_page=30` |
| Merge requests assigned to me | `GET /merge_requests?scope=assigned_to_me&state=opened&per_page=30` |
| Merge requests for my review | `GET /merge_requests?scope=reviews_for_me&state=opened&per_page=30` |
| Project details | `GET /projects/{project_id}` |
| Project open issues | `GET /projects/{project_id}/issues?state=opened&per_page=30` |
| Project open merge requests | `GET /projects/{project_id}/merge_requests?state=opened&per_page=30` |
| Project pipelines | `GET /projects/{project_id}/pipelines?per_page=20` |

Project-specific shortcuts accept only canonical positive decimal numeric IDs; they reject project path names, URL encodings, signs, leading zeroes, query strings, fragments, extra path segments and overflow. The builder returns only a fixed relative path, never a caller-supplied verb or full URL. Applying a shortcut locks the console to GET until the owner explicitly selects Advanced Console. These shortcuts do not create or edit projects, issues, merge requests or pipelines, do not approve or merge merge requests, and do not trigger or cancel pipelines.

Official references:
- https://docs.gitlab.com/api/projects/
- https://docs.gitlab.com/api/issues/
- https://docs.gitlab.com/api/merge_requests/
- https://docs.gitlab.com/api/pipelines/
- https://docs.gitlab.com/api/rest/authentication/

## Built-in API presets

The following presets configure official HTTPS API endpoints. The owner must supply a credential they created or obtained from the provider; Ritav stores it in Android Keystore and never embeds it in a graph label or exported workspace.

| Preset | Default endpoint | Authentication | Test request |
|---|---|---|---|
| GitHub REST API | `https://api.github.com` | Bearer token | `GET /user` |
| GitLab REST API | `https://gitlab.com/api/v4` | `PRIVATE-TOKEN` header | `GET /user` |
| Figma REST API | `https://api.figma.com/v1` | `X-Figma-Token` header | `GET /me` |
| Slack Web API | `https://slack.com/api` | Bearer token | `POST /auth.test` |
| Telegram Bot API | `https://api.telegram.org/bot__RITAV_SECRET_PATH__` | Keystore URL-path token | `GET /getMe` |
| Microsoft Graph | `https://graph.microsoft.com/v1.0` | Delegated Bearer token | `GET /me` |
| Linear GraphQL API | `https://api.linear.app/graphql` | Raw API key in `Authorization` | GraphQL `viewer` query |

Official API references:
- GitHub REST authentication: https://docs.github.com/en/rest/authentication/authenticating-to-the-rest-api
- GitHub authenticated user: https://docs.github.com/en/rest/users/users#get-the-authenticated-user
- GitHub workflow runs: https://docs.github.com/en/rest/actions/workflow-runs#list-workflow-runs-for-a-repository
- GitHub workflow run details: https://docs.github.com/en/rest/actions/workflow-runs#get-a-workflow-run
- GitHub workflow jobs: https://docs.github.com/en/rest/actions/workflow-jobs#list-jobs-for-a-workflow-run
- GitHub workflow run artifacts: https://docs.github.com/en/rest/actions/artifacts#list-workflow-run-artifacts
- GitLab REST authentication: https://docs.gitlab.com/api/rest/authentication/
- Figma REST authentication: https://developers.figma.com/docs/rest-api/authentication/
- Slack `auth.test`: https://docs.slack.dev/reference/methods/auth.test/
- Telegram Bot API `sendMessage`: https://core.telegram.org/bots/api#sendmessage
- Microsoft Graph `GET /me`: https://learn.microsoft.com/en-us/graph/api/user-get?view=graph-rest-1.0
- Linear GraphQL getting started: https://linear.app/developers/graphql?noRedirect=1

These are API presets, not complete OAuth integrations. Ritav does not currently run the providers' OAuth consent/refresh flows for these presets. The GitHub preset uses `GET /user` rather than the unauthenticated `/zen` endpoint so its connection test verifies that the supplied credential authenticates. Prefer a fine-grained personal access token; GitHub documents that this endpoint requires no fine-grained token permissions. A classic personal access token needs `read:user` to receive the private user response; without that scope it still authenticates but returns the public user response. The preset sends `Authorization: Bearer`, `Accept: application/vnd.github+json`, and the documented API version `2026-03-10`. For later repository, issue, workflow or pull-request operations, select only the endpoint-specific fine-grained permissions needed for those actions. For Microsoft Graph, `/me` requires a delegated user token and is not an app-only token test. The Figma `/me` check requires the token to have the provider's `current_user:read` permission. The user remains responsible for granting only the scopes needed for the intended actions.

### OAuth integration boundary

The Authorization Code + PKCE, token-exchange, refresh-request and Keystore primitives are documented above. They are not yet connected to a provider's consent screen or to the saved connector execution lifecycle.

The pending PKCE verifier must remain in memory until a matching callback has been validated and exchanged. It must never be logged or included in workspace backups. Browser launch, provider registration and endpoint allowlists, refresh policies for providers other than GitHub Device Flow, and provider-side revocation still require provider-specific implementation and tests.

An API preset does not automate a provider's native mobile app or desktop editor. Blender, Unity, Unreal Engine, IDEs and locally installed creative tools require a separately installed, paired and permission-scoped local adapter; do not treat an HTTPS API preset as that adapter. All normal connector controls still apply: project isolation, explicit user consent, origin checks, LOCAL-ONLY blocking, Keystore storage, bounded responses and revocation.

## Desktop software quick-launch catalog

The remote-host panel offers curated launch hints for common IDEs (VS Code, Android Studio, IntelliJ IDEA, PyCharm, WebStorm and Rider), creative applications (Blender, Krita, GIMP, Inkscape, Audacity and OBS Studio), API tools (Postman and Insomnia), game engines (Unity Hub, Unreal Editor, Godot) and the Steam launcher.

- These are app/process identifiers, not shell commands or remote code-execution requests.
- A preset only fills the target field. The user still presses Open App.
- The controller checks revocation and its OPEN_APP grant; the paired host must separately advertise and grant open-app.
- The paired Rust host accepts only the eighteen curated catalog targets; arbitrary executable names, paths, arguments and shell payloads are rejected.
- Installation detection is conservative: Windows/Linux check exact executable names on PATH; macOS checks /Applications and ~/Applications app bundles. Undetected apps are not shown as installed even if they may exist elsewhere.
- iOS does not receive desktop-only presets.
- The paired desktop host reports Steam support only when it detects the Steam client in the current OS-specific catalog. Adapter v1.11.0 adds a separate Steam Library panel; the UI does not show it for older hosts or when Steam is not reported as installed. For non-standard installations the desktop owner can set `RITAV_STEAM_ROOT` to the Steam root directory. The owner must also append `steam-library-read` to the comma-separated `RITAV_ALLOWED_CAPABILITIES` list (retain any other grants already needed); the Android controller has a separate **Read Steam Library** capability toggle.
- **Scan Installed Games** reads only bounded Steam text KeyValues files: `steamapps/libraryfolders.vdf` and `steamapps/appmanifest_<AppID>.acf`. It starts from standard platform locations, or the desktop owner's explicit `RITAV_STEAM_ROOT`, follows only up to 24 configured library roots and visits at most 4,096 `steamapps` directory entries and reads at most 512 manifests of 128 KiB each. The parser is bounded by 16 nesting levels and 8,192 entries; entries are listed only when the manifest App ID matches its filename, `StateFlags` contains the fully-installed bit, `installdir` is one safe folder name, and the `steamapps/common/<installdir>` directory is a regular non-symlink directory. At most 24 names and App IDs are returned. No Steam login, account, shortcuts, cookies, game file contents, binary VDF or network API is read.
- **Review Game Launch** requires a numeric App ID; the confirmation dialog precedes the launch request. The host re-scans its local installed manifest list and accepts only a canonical positive ID from that list. Steam scanning requires the new `steam-library-read` host allowlist and controller **Read Steam Library** grant. Launch separately requires both controller and host-owner `open-app` grants; it opens only the fixed `steam://run/<AppID>` URL handler (`explorer.exe`, `open`, or `xdg-open` by OS); it does not execute a game binary, use a shell, pass caller-controlled launch arguments or initiate installs. The operating system handing off the URI does not prove the Steam client or game has started. No background game control is included.
- The Steam quick-launch catalog entry opens `steam://open/games` through the operating-system Steam handler; launching an individual game uses the separately confirmed App ID action. The current bridge exposes generic app launch, not application-specific project editing or scene automation. Read-only metadata/signature verification exists for VS Code/JetBrains, Blender, Unity and Godot project/document targets. Desktop adapter v1.10.0 adds a bounded static Godot main-scene check: it reads the configured run/main_scene, counts .tscn node/resource sections, and checks res:// references stay inside the approved project without symlinks. UID-based references are left unresolved. This is not full Godot parsing, script inspection, editor execution, build validation or scene editing. Dedicated editing, scene automation and game-control adapters still require separately versioned host-side protocols with explicit file/project scopes and approval. A quick-launch hint is not an editor/game-engine plugin.

Postman and Insomnia are API-client desktop launch targets only. Ritav does not read their local collections, environment variables, cookies or credentials, and they are not eligible for `open-project` through this catalog.

- Postman desktop app platform support: https://learning.postman.com/docs/getting-started/installation/install-app/
- Steamworks App launch URL reference: https://partner.steamgames.com/doc/api/ISteamApps
- Insomnia desktop app platform support: https://developer.konghq.com/insomnia/


## Godot static scene verification (desktop adapter v1.10.0)

The existing owner-approved inspect-project action adds a read-only Godot scene summary after the user selects a Godot project:

- Requires a regular, non-symlink project.godot inside the owner-approved project root.
- Reads at most 64 KiB / 4,096 lines of project settings and only accepts one quoted [application] run/main_scene path.
- Resolves res:// paths component-by-component; empty, hidden, dot/traversal, encoded, absolute, cross-project and symlink paths are rejected. uid:// references are recognized but not resolved through Godot's cache.
- Reads at most 256 KiB / 20,000 lines of a text .tscn main scene and examines at most 128 external-resource declarations. It reports section counts and the number of project-local resources verified or rejected; scene text and script contents are not returned.
- Binary .scn files are only identified as present. External references are checked for regular-file existence, not recursively parsed.

The check does not launch Godot, parse GDScript, execute editor plugins, build the project, modify scenes or establish that the game runs. It is a bounded static consistency check, not a Godot parser or a sandbox against privileged local processes.
## Optional desktop adapter discovery

A paired host may include an optional `adapters` array in its authenticated `/api/health` response:

```json
{
  "os": "Windows",
  "hostname": "Design workstation",
  "capabilities": ["system-info", "open-app", "steam-library-read"],
  "adapters": [
    {"id": "blender", "displayName": "Blender", "version": "1.11.0"},
    {"id": "vscode", "displayName": "Visual Studio Code", "version": "1.11.0"}
  ]
}
```

- The Rust host reports only applications found by its conservative OS-specific detection; the current catalog has at most 18 entries.
- `version` identifies Ritav's launcher/verification adapter implementation (currently `1.11.0`), not the installed third-party application's own version.
- Adapter IDs are allowlisted, duplicates are removed, and the Android client list is bounded to 20 entries.
- Each entry requires a bounded display name and version; malformed or unknown IDs are ignored.
- Missing `adapters` remains distinct from an explicit empty array so older companion hosts remain compatible.
- Discovery is informational metadata only. It does not grant file, project, editor, scene, terminal or game-control permissions, and it does not prove that an application-specific adapter can execute operations.
- Any future write/editor/scene action must use a separately versioned, paired-host protocol with explicit project/file scopes, capability checks, approval for writes, audit logs and revocation.

The host-side launcher allowlist is implemented in `rust-core/src/desktop_adapters.rs`. It starts no shell and supplies no caller-controlled arguments. App-launch permission still requires both controller and host-owner grants; discovery metadata alone is not authorization. VS Code has a scoped file read/edit/backup path. Read-only project verification covers VS Code/JetBrains, bounded JavaScript/Node npm package-lock v1/v2/v3, Python Pipenv lockfile, Python, Go, Rust/Cargo, Java/Kotlin Maven/Gradle, PHP Composer, Dart/Flutter pubspec, Ruby/Bundler, .NET/NuGet and Swift Package Manager lockfile checks on adapter v1.29.0. Unity includes bounded read-only `Packages/manifest.json` dependency inspection and enabled-scene YAML structure counts; package IDs, versions, registry URLs, hashes, private package names, scene paths/names, object names, script identifiers, GUIDs and serialized values are withheld. Godot project markers and bounded creative-document format signatures remain read-only; this is not package installation, full dependency validation, build validation, general-purpose creative editing, scene automation or game control. Unreal `.uproject` manifests also receive bounded read-only validation; only module/plugin/platform counts are returned, while identifiers and engine metadata remain withheld.

## Project and creative-document verification (read-only, adapter v1.29.0)

The paired desktop host exposes one explicit action for VS Code, JetBrains IDEs (Android Studio, IntelliJ IDEA, PyCharm, WebStorm and Rider), Blender, Unity, Godot, Krita, GIMP, Inkscape and Audacity. Unreal is supported for one approved `.uproject` file: a strict, bounded JSON subset is inspected read-only (16 KiB/512 lines; 64 modules, 128 plugins, 32 target platforms and 16 additional plugin paths). Unity reads one `Packages/manifest.json` and one `ProjectSettings/EditorBuildSettings.asset`, requiring regular non-symlink paths. The dependency JSON is capped at 16 KiB/512 lines/256 entries. Enabled-scene metadata is capped at 16 KiB/512 lines, at most 8 `Assets/*.unity` files, each capped at 256 KiB/20,000 lines and 8,192 object records. Only counts and fixed recognized-package labels / Unity scene object-class counts are returned; package IDs, versions, registry URLs, hashes, private names, scene paths/names, object names, script identifiers, GUIDs and serialized values are withheld. No Unity package resolution, download, installation, editor, build tool, script or project command runs. This is not full Unity YAML/schema validation or build validation. The selected `adapterId` must match an installed host-reported adapter. The request accepts exactly `adapterId` and `path`, and the target must remain inside desktop-owner configured `RITAV_ALLOWED_PROJECT_ROOTS`.
- Unity manifest inspection reads only the `dependencies` object; each key must be a bounded reverse-domain-style identifier and each value a non-empty string. Registry scopes and all other top-level metadata are not interpreted or returned. This is a bounded structural recognizer, not full Package Manager validation or dependency resolution.
- Unity scene inspection reads only enabled scene paths from `EditorBuildSettings.asset`, then parses a conservative subset of Unity YAML document headers. It counts fixed object classes only and never returns object names, script GUIDs, asset paths or serialized property values. It rejects symlink/traversal paths, duplicate anchors, malformed headers and over-limit input. It does not resolve scene assets, inspect scripts, load scenes, run Unity or validate the full Unity serialization schema.

- The Android controller must grant **Workspace Files** and the desktop owner must grant `file-workspace` in `RITAV_ALLOWED_CAPABILITIES`. This remains a default-denied host capability.
- VS Code/JetBrains scans are bounded to 60 source/config/module files, 80 directories, 4,000 directory entries, depth 5, 8 MiB per candidate file, 180 characters per relative path and a 7 KiB response. Hidden directories/files, common generated/dependency folders, likely credentials and symlinks are skipped.
- Adapter v1.12.0 additionally checks at most three discovered `package.json` files in VS Code/JetBrains workspaces, each capped at 16 KiB, after resolving the path inside the approved workspace and rejecting symlinks, hidden paths and generated/dependency folders. It parses JSON only and reports validity, dependency-name counts and fixed allowlisted framework labels (React, Next.js, Vue, Nuxt, Svelte, Angular, Express, NestJS, Vite, TypeScript, Expo, React Native, Electron, Astro, Remix and SolidJS). Package names, versions, values, script names and script bodies are not returned; no package install, package-manager, build or script command is run. Malformed JSON/sections, unsafe paths and oversized files are represented only as skipped/invalid summaries.
- Adapter v1.13.0 additionally inspects at most three `requirements*.txt` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It uses the existing approved-root, canonical path, symlink and generated-folder checks, then extracts only leading package identifiers from ordinary requirement declarations. A fixed allowlist recognizes Python packages/tools such as Django, Flask, FastAPI, Streamlit, Gradio, SQLAlchemy, Pydantic, pytest, NumPy, pandas, PyTorch, TensorFlow, scikit-learn, Jupyter and Transformers. Raw lines, package names, versions, URLs, index options and private dependency names are never returned. Pip options, direct URLs and local paths are not treated as package declarations; known provider-token patterns cause the file to be skipped. This is name-based ecosystem recognition, not full pip/PEP 508 validation, dependency resolution or package installation.
- Adapter v1.14.0 additionally checks at most three `pyproject.toml` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It reads only the PEP 621 `[project].dependencies` and `[project.optional-dependencies]` arrays, accepting a deliberately constrained subset of single-line TOML strings and comma-separated arrays. Nested values, multiline strings, non-string array entries, malformed arrays, unsafe paths, symlinks and known token patterns are skipped. Only package declaration counts and fixed Python framework/tool labels are returned; package names, versions, project metadata and raw dependency strings are withheld. This is not a full TOML parser, Poetry-specific dependency parser, PEP 621 validator or dependency resolver.
- Adapter v1.15.0 additionally checks at most three `go.mod` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It recognizes the module directive and ordinary one-line or parenthesized `require` declarations with version tokens. A fixed allowlist labels selected Go libraries (Gin, Echo, Fiber, Chi, Gorilla Mux, gRPC, Protocol Buffers, GORM, Ent, pgx, PostgreSQL driver, Testify, Cobra, Redis client, Prometheus client, AWS SDK for Go, Zap, Fx and fasthttp). Only declaration counts and allowlisted labels are returned; module paths and version strings are withheld. Malformed declarations, unsafe paths, symlinks and known token patterns are skipped. This is a bounded recognizer, not a full Go module parser, dependency resolver or build validation.
- Adapter v1.16.0 additionally checks at most three `Cargo.toml` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It recognizes versioned entries only in root `[dependencies]`, `[dev-dependencies]` and `[build-dependencies]` tables, including simple inline tables with `version` and optional `package` alias fields. A fixed allowlist labels selected Rust crates (Tokio, Serde, Serde JSON, Reqwest, Axum, Actix Web, Rocket, Tonic, Protocol Buffers, SQLx, Diesel, SeaORM, Clap, anyhow, thiserror, tracing, Rayon, Bevy, Tauri, egui/eframe, Polars, UUID and Chrono). Only declaration counts and allowlisted labels are returned; crate names and version requirements are withheld. Target-specific tables, workspace-inherited/path/Git-only dependencies, multiline inline tables, unsupported values, malformed declarations, unsafe paths, symlinks and known token patterns are not interpreted. This is a constrained Cargo TOML recognizer, not a full TOML/Cargo parser, dependency resolver or build validation.
- Adapter v1.17.0 additionally inspects at most three `pom.xml` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. A bounded XML reader considers only direct `project/dependencies/dependency/artifactId` elements and uses a fixed allowlist for selected Java/Kotlin libraries (Spring Boot, Spring MVC/Security, Hibernate, Servlet APIs, SLF4J, Logback, JUnit, Mockito, Jackson, Lombok, JDBC drivers, Kafka, AWS SDK, OkHttp, Gson and Kotlin libraries). Only dependency counts and fixed labels are returned; artifact IDs and versions are withheld. DTD/entity declarations, malformed nesting, nested markup inside `artifactId`, unsafe paths, symlinks and known token patterns are rejected/skipped. Dependency management, profiles, plugin dependencies and non-direct declarations are not included. This is not full XML/Maven validation, effective-POM resolution or dependency resolution, and Maven is never executed.
- Adapter v1.18.0 additionally inspects at most three `build.gradle` / `build.gradle.kts` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. A bounded, non-executing Gradle DSL recognizer considers one root `dependencies {}` block and direct one-line double-quoted `group:artifact:version` declarations in a fixed set of dependency configurations. Groovy whitespace notation and Groovy/Kotlin function-call notation are supported; single-quoted Groovy coordinates are skipped. A fixed allowlist labels selected Java/Kotlin libraries (Spring Boot, Spring MVC/Security, Hibernate, Servlet APIs, SLF4J, Logback, JUnit, Mockito, Jackson, Lombok, JDBC drivers, Kafka, AWS SDK, OkHttp, Gson, Kotlin and Ktor libraries). Only declaration counts and fixed labels are returned; full coordinates and version strings are withheld. Dynamic versions, project references, version catalogs, map notation, dependency constraints, nested declarations, block comments, unsupported/malformed syntax, unsafe paths, symlinks and known token patterns are skipped or fail closed. This is not a Gradle parser or dependency resolver; Gradle is never executed.
- Adapter v1.31.0 additionally inspects at most three standard Gradle `libs.versions.toml` catalogs in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines, with at most 256 library aliases and 2 KiB per line. It reads only single-line `[libraries]` inline tables containing a bounded `module` or `group`/`name` pair and an optional literal `version` or `version.ref`; the recognized `[versions]`, `[plugins]` and `[bundles]` sections are not used to infer dependencies. Only alias counts and fixed allowlisted Java/Kotlin ecosystem labels are returned. Alias names, module coordinates and version values are withheld. Unknown sections/fields, nested tables, malformed inline values, unsafe paths, symlinks, oversized input and known token patterns fail closed. This is not a general TOML parser, plugin catalog validator or Gradle dependency resolver; Gradle scripts and commands are never executed.
- Adapter v1.32.0 additionally inspects the standard Gradle version catalog `[plugins]` section alongside `[libraries]`. At most 128 plugin alias records are accepted per catalog (the existing 3-file, 16 KiB, 512-line and 2 KiB-per-line bounds still apply). Each plugin entry must be a bounded inline table with one validated `id` and at most one literal `version` or `version.ref`; known IDs are mapped to fixed labels for Android Gradle Plugin, Kotlin plugins, KSP, Hilt, Google Services, Firebase Crashlytics, Spring Boot and selected build-quality plugins. Only plugin alias counts and fixed recognized labels are returned; aliases, plugin IDs and versions are withheld. Unknown fields, invalid IDs, duplicate alias names, excessive records, unsafe paths, symlinks and known token patterns fail closed. This remains a constrained catalog subset, not a general TOML validator or Gradle plugin resolver; no plugin is applied and no Gradle command runs.
- Adapter v1.19.0 additionally checks at most three `composer.json` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It parses the JSON root and reads only the `require` and `require-dev` object maps; dependency names are validated as package/platform identifiers, but raw names and version constraints are withheld. A fixed allowlist labels selected PHP ecosystem packages (Laravel, Symfony, Slim, CodeIgniter, CakePHP, Doctrine, PHPUnit, Pest, PHPStan, Psalm, Guzzle, Monolog, Carbon, Twig, AWS SDK, Flysystem and related packages). Only declaration counts and fixed labels are returned. Malformed maps, non-string constraints, unsafe package identifiers, oversized files, unsafe paths, symlinks and known token patterns are skipped or fail closed. Composer scripts, plugins and install commands are never run; this is not full Composer schema validation or dependency resolution.
- Adapter v1.20.0 additionally inspects at most three `pubspec.yaml` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. A constrained, non-executing YAML recognizer reads only root `dependencies` and `dev_dependencies` maps, accepts direct scalar version constraints and the exact nested `sdk: flutter` form, and validates package identifiers. It returns only declaration counts and fixed Dart/Flutter ecosystem labels; package names and version constraints are withheld. YAML aliases, tags, collections, path/Git/hosted maps, unsupported indentation, malformed entries, duplicate declarations, unsafe paths, symlinks and known token patterns are skipped or fail closed. This is not a full YAML/pubspec validator, dependency resolver or build validation, and no Flutter/Dart command is run.
- Adapter v1.21.0 additionally inspects at most three `Gemfile.lock` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. A bounded lockfile recognizer reads only package specification entries in `GEM`, `GIT` and `PATH` source sections, validates gem identifiers/version tokens, and returns only the resolved specification count plus fixed Ruby ecosystem labels. Gem names, versions and remote/source values are withheld; Ruby code, `Gemfile` DSL, Bundler commands and dependency installation are never executed. Unsupported or malformed entries, tabs/control characters, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not full Bundler lockfile validation or dependency resolution.
- Adapter v1.22.0 additionally inspects at most three `packages.lock.json` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines. It accepts only NuGet lockfile root `version: 1` and target-framework dependency maps containing package objects with `Direct` or `Transitive` type and a resolved version string. Optional requested ranges, content hashes and nested dependency maps are validated but never returned. Only specification counts and fixed .NET ecosystem labels are exposed; package IDs, versions, hashes and framework values are withheld. Unsupported package types, malformed structures, unsafe package IDs, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not full NuGet schema validation or restore/dependency resolution; no `dotnet` command is run.
- Adapter v1.26.0 additionally inspects at most three `Pipfile.lock` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines, with at most 512 package declarations across no more than 16 categories. It accepts the documented `pipfile-spec: 6` JSON layout with `_meta`, `default`, `develop` and custom category maps. It validates the SHA-256 lock hash, bounded source metadata, normalized Python package names, version/VCS source fields, optional markers/extras/index values and SHA-256 package hashes. Only package counts and fixed Python ecosystem labels are returned; package names, versions, hashes, index names, markers and source locations are withheld. Unknown metadata/package keys, unsupported spec versions, malformed categories or package records, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not a full Pipenv schema validator, dependency resolver or installation check; no Pipenv/Python command is run.
- Adapter v1.30.0 additionally inspects at most three `poetry.lock` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines, with at most 512 package records and 2 KiB per line. It recognizes a constrained Poetry lock subset for lock versions 1.1, 2.0 and 2.1: `[[package]]` records must contain bounded quoted names/versions, while only the known package dependency/extras/source and metadata/files tables are accepted. An optional metadata content hash is checked as a 64-character hexadecimal digest. Only record counts and fixed Python ecosystem labels are returned; package names, versions, groups, file hashes, dependency values and source metadata are withheld. Unknown table shapes, malformed records, unsupported lock versions, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not a general TOML/Poetry validator or dependency resolver; no Poetry, Python or package-install command runs.
- Adapter v1.25.0 additionally inspects at most three `package-lock.json` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines, with at most 512 installed package records per file and a 32-level nesting cap for v1. It recognizes npm lockfile versions 1, 2 and 3: v1's nested `dependencies` tree and v2/v3's `packages` map. The workspace-root record is not counted; scoped and nested package identities are validated. Only installed-record counts and fixed Node.js ecosystem labels are returned. Package names, versions, resolved URLs/paths and integrity strings are withheld. Unknown lockfile versions, malformed package paths/metadata, excessive v1 depth/counts, unsafe dependency maps, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not npm dependency resolution or package-manager/build validation; no npm command or lifecycle script is run.
- Adapter v1.23.0 additionally inspects at most three `Package.resolved` files in VS Code/JetBrains workspaces, each capped at 16 KiB and 512 lines, with a maximum of 256 pins per file. It recognizes SwiftPM schema versions 1 (`object.pins`) and 2/3 (`pins`), validates the supported pin/state shapes and version-3 origin hash, and reports only pin counts plus fixed Swift ecosystem labels. Package identities, repository locations, revisions, branches, versions and origin hashes are withheld. Unknown schema versions, malformed pins, unsafe paths, symlinks, oversized files and known token patterns fail closed. This is not full SwiftPM/Xcode project validation, dependency resolution or build validation; no Swift/Xcode command is run.
- Unity requires a regular `Assets` directory, a regular `ProjectSettings` directory and either `ProjectSettings/ProjectVersion.txt` or a manifest below a regular, non-symlink `Packages` directory. The bounded listing recognizes C# source, assembly-definition and graphics-shader metadata. Unity Hub project opening remains disabled; this action does not invoke Unity.
- Godot requires a regular, non-symlink `project.godot` manifest. The bounded listing recognizes GDScript, shader, scene (`.tscn`) and resource (`.tres`) file metadata. The verifier does not launch the game/editor or run project scripts.
- Blender `.blend`, Krita `.kra` / OpenRaster `.ora`, GIMP `.xcf`, Inkscape `.svg` / `.svgz` and Audacity `.aup3` / `.aup` files receive a fixed header check capped at 4 KiB. The verifier checks format signatures only; it does not parse or decompress the document, and it does not make an invalid file valid merely because its extension is accepted.
- JetBrains reports only whether the `.idea` directory exists and the number of `.iml` module files in the bounded listing. The contents of `.idea` are not opened. Project and source file contents are not sent to Ritav, any model or provider.
- No build commands, scripts, editor extensions or scenes are executed, and no project/document is changed. Results are transient and are not written to Room, workspace history, workflow logs, chat or host audit records. Host audit stores only the request digest.
- The separate `open-project` action still requires its own trust confirmation. Verification does not establish that a project builds, compiles, opens successfully or is free of defects; it is bounded marker/signature identification only.

## Inkscape SVG replacement (preview, apply and one-use rollback; adapter v1.9.0)

Inkscape SVG replacement is a direct-user creative-document workflow with its own `adapterId: "inkscape"` and protected backup namespace. It does not reclassify SVG data as a VS Code workspace edit.

- The Android controller must grant **Edit Project Files** and the desktop owner must independently grant `file-content-write`; the host grant is default-denied. The user requests a preview, then separately taps **Apply Reviewed SVG**.
- Requests accept only the documented fields for each action. The target must resolve to a regular, non-symlink, uncompressed `.svg` file inside the desktop owner's canonical `RITAV_ALLOWED_PROJECT_ROOTS`; Inkscape must be detected as installed. Compressed `.svgz` remains verification-only.
- Current and proposed documents are limited to 8 KiB UTF-8. The guard requires an SVG root and closing tag and rejects DTD/entities, scripts, foreignObject, event-handler attributes, JavaScript, file URLs and common external URL references. This conservative lexical filter is not a complete XML parser or formal SVG sanitizer; review only trusted, simple SVG documents.
- The preview returns the canonical file path, before/after SHA-256 values, a random operation ID and a complete before/after review. Android retains the proposed bytes only in process memory and expires an unapplied preview after two minutes.
- Apply re-resolves the approved path, verifies the replacement hash and re-reads the current SVG to match the preview hash. It creates a separate owner-private backup and adapter-specific manifest outside every approved project root before a same-directory atomic replacement, then reads back and verifies the applied SHA-256. The host refuses new edits when the bounded backup store is full or an existing record is ambiguous or corrupt.
- Rollback requires a separate direct user action and the matching operation ID. The host verifies the manifest, age, backup integrity and current applied SHA-256 before restoring; it refuses to overwrite later edits, verifies the original SHA-256 after restore and consumes the one-use backup. Backups are capped at 20 records / 512 KiB / 30 days and Unix permissions are restricted to 0700/0600.
- SVG content is not executed, decompressed, uploaded, inserted into chat or task history, or written to host audit records. This remains a conservative text-only SVG replacement path, not full XML-aware editor integration.

## VS Code one-file content inspection (read-only, adapter v1.4.0)

A separate direct-user action can read one selected VS Code workspace text file after a confirmation dialog. This is not an agent tool, workflow node, background scanner or write API.

- The paired host must report VS Code adapter version 1.4.0. The user must grant **Read Project File Contents** on the Android controller and the desktop owner must separately add file-content-read to RITAV_ALLOWED_CAPABILITIES. The grant is not enabled by default; the existing file-workspace grant alone is insufficient.
- The request accepts exactly adapterId, projectPath and relativePath, and only adapterId: "vscode". projectPath must resolve inside the desktop owner's canonical RITAV_ALLOWED_PROJECT_ROOTS; relativePath must be a single relative path beneath that workspace.
- Absolute paths, traversal segments, hidden components, symlinks, generated/dependency/cache directories, credential-like filenames and non-allowlisted extensions are rejected. The host canonicalizes each path component and checks containment again before opening the selected file.
- Only one regular UTF-8 text file of at most 16 KiB is read. Binary/control-character content is rejected. The existing outbound sensitive-content firewall checks known API-key/private-key/payment-card patterns, and an additional local scan checks common OpenAI, Google, GitHub, Slack and GitLab token prefixes even when they appear inside quoted source text. This is a heuristic filter, not a guarantee that every password, token or personal detail will be detected; users must select only files they are willing to reveal.
- No file is changed, created, saved, executed or sent to a model/provider. The result is returned to the paired Android UI as a transient banner; the ViewModel does not put it in chat, remote task logs, workspace audit events or workflow context. The desktop host audit records only a SHA-256 digest of the request target, not the file contents.
- The paired-host request is authenticated with the host pairing token, timestamp, nonce and HMAC. The direct LAN HTTP bridge does not encrypt response contents by itself. Use a trusted private network or a VPN such as Tailscale; never expose the host port to the public internet.
- The reader is intentionally not registered with PersonalHostEngine agent/workflow dispatch. It requires a direct UI confirmation and its separate controller capability, in addition to the host owner's independent allowlist.

This increment does not permit editing, patching, file creation/deletion, diff approval, project builds, extension execution or rollback. Those require a separate versioned write protocol with preview, exact changed-file scope, explicit approval, post-write verification and recoverable rollback.


## VS Code full-file edit preview (read-only, adapter v1.5.0)

The paired desktop host can generate a before/after review for one existing VS Code workspace text file. This increment is deliberately preview-only; it cannot apply the proposed replacement.

- The host must report VS Code adapter version 1.5.0 or newer. The Android controller must separately grant **Edit Project Files**, and the desktop owner must add file-content-write to RITAV_ALLOWED_CAPABILITIES. Actual apply/rollback requires v1.6.0; a v1.5.0 host remains preview-only. This capability is not granted by default. The existing file-workspace or file-content-read grant alone is insufficient.
- The request accepts exactly adapterId, projectPath, relativePath and replacementContent, and only adapterId: "vscode". The selected workspace must remain inside an owner-configured canonical RITAV_ALLOWED_PROJECT_ROOTS; the relative path must pass the existing no-symlink, no-hidden-path, no-generated/dependency-path and extension allowlists.
- The current file must be UTF-8 text and no larger than 16 KiB. Proposed replacement text is limited to 8 KiB. Binary/control characters and content matching known API-key/private-key/payment-card checks or common provider token prefixes are blocked. These are heuristics and cannot guarantee detection of every secret or personal detail.
- The preview returns the source SHA-256, proposed SHA-256, and full current/proposed text. It does not call a writer, create a backup, change file permissions, execute the file, stage changes or commit to Git. The Android review state lives only in process memory and is not added to workspace history, chat, workflow logs or the desktop audit record.
- The HTTP request is authenticated with the existing pairing token, timestamp, nonce and HMAC. The direct LAN HTTP response remains unencrypted and unsigned; use a trusted private network or VPN, and never expose the host port publicly.
- A later apply action must recheck the exact source SHA-256, obtain a fresh user confirmation for the exact diff, create a protected recovery copy, write safely, verify the resulting SHA-256 and expose a bounded rollback action. Do not infer that preview approval grants any write authority.


## VS Code confirmed file apply and one-use rollback (adapter v1.6.0)

Adapter v1.6.0 extends the v1.5 preview flow with two separate host routes: apply and rollback. Both are independently gated by the default-denied `file-content-write` capability and remain direct user actions; agent/workflow dispatch does not receive an apply tool.

- The v1.6 host reports a random 256-bit `operationId` in the preview response. Android keeps that ID, source/replacement SHA-256 values and replacement text only in transient process memory. The Apply control is available only when the paired host reports VS Code adapter `1.6.0`; v1.5 hosts remain preview-only.
- Android requires the owner to tap **Apply Reviewed Edit** while the preview is less than two minutes old. Closing or losing the process-only preview discards the controller-side authorization state. This is a fresh confirmation for the exact full-file replacement, not approval for future edits.
- The apply request accepts exactly `adapterId`, `projectPath`, `relativePath`, `baseSha256`, `replacementSha256`, `replacementContent` and `operationId`. The host validates the exact schema, owner-configured project root, regular-file path, UTF-8 content and secret heuristics; verifies the replacement SHA-256; reads the current source and requires it to match the preview's base SHA-256.
- Before replacement, the host creates an operation-ID-named backup and manifest outside the selected workspace. The default backup location is under the current user's application state directory; `RITAV_FILE_BACKUP_DIR` may override it only with an absolute path. On Unix, the directory is restricted and verified as mode 0700 and backup/manifest files are created as mode 0600. On Windows, the resolved backup path must remain inside the current user's `LOCALAPPDATA` ACL boundary. If the private directory cannot be established or verified, the host refuses the edit.
- The host creates a temporary file in the target directory, preserves the original file permissions, re-resolves the relative path, checks again for symlinks/non-regular files, re-reads the bounded source and rechecks the base SHA-256 immediately before replacement. POSIX uses same-volume rename and syncs the backup/project directory metadata; Windows uses `ReplaceFileW` and flushes the individual backup/temp file handles. The standard Windows path does not claim a parent-directory metadata flush guarantee across sudden power loss. The host then reads the resulting file back and compares its SHA-256 with the reviewed replacement hash. An apply response is accepted by Android only when operation ID, path, both hashes and verified/write flags match.
- Rollback accepts only the project path, relative path, operation ID, expected applied SHA-256 and original SHA-256. The host validates the protected manifest and backup hash, and refuses to overwrite a file that has changed since the apply. A successful rollback uses the same atomic-replacement path, verifies the restored SHA-256, then consumes the backup and manifest. The operation ID is known before Apply so Android can attempt recovery if the HTTP success response is lost. Rollback retries are idempotent: when a prior rollback already restored the exact original SHA-256 and consumed its backup, the host reports `alreadyRestored: true`; when the file differs from both expected states, it refuses to overwrite the file.
- File contents and backup IDs are not written to chat, workflow history, workspace history or host audit records. Host audit stores the request digest and route metadata only. File apply/rollback never executes the file, runs editor tasks/extensions, stages Git changes or creates commits.
- This is a bounded full-file replacement, not a structured diff/patch editor. It is not a complete secret detector, and it does not isolate the editor or protect against a privileged local process racing filesystem operations. The direct LAN HTTP response is not encrypted or signed by the transport; use only a trusted private network/VPN and never expose the host port publicly.
- The backup persists on the desktop host for up to 30 days. The host expires older pairs on the next Apply, allows at most 20 active records and 512 KiB total, scans at most 128 directory entries and refuses new edits rather than evicting live backups when the quota is full. The Backup Recovery Manager below can rediscover these host-persisted records after the Android app is restarted.



## VS Code structured line-patch preview (adapter v1.8.0)

The paired host exposes `POST /api/control/preview-project-file-patch`, separately gated by the default-denied desktop-owner `file-content-write` capability and Android **Edit Project Files** controller grant. This is a review-only operation; it never writes a file.

- The exact request fields are `adapterId: "vscode"`, `projectPath`, `relativePath` and `patch`. The patch is an array of 1–64 operations; each operation contains only `startLine` (positive, 1-based), `expectedLines` and `replacementLines`. The encoded patch is limited to 8 KiB; each operation is bounded to 256 expected and replacement lines.
- Operations must be ordered and non-overlapping. Before applying an operation, the host compares every expected line against the current source at the requested line range. Any stale context, invalid range, overlap, extra field or malformed line fails closed. Operations are applied bottom-up so earlier line indexes remain stable.
- The host reads only one approved, safe, bounded UTF-8 file and applies the existing sensitive-content and binary/control-character checks to source and result. It preserves whether the source ended in a newline and caps the resulting replacement at 8 KiB.
- A successful preview returns the normal before/after text and SHA-256 values, plus `patchVersion: "1.0.0"`, `editMode: "structured-line-patch"`, a transient replacement text and a one-use operation ID. Android verifies the returned path, adapter, mode, hashes and replacement SHA-256 before placing the result in the existing two-minute confirmation flow. Apply still uses the existing atomic replacement, protected backup and source-hash conflict guard.
- Structured patch preview is a deterministic line-edit primitive, not a semantic AST merge or a sandbox. It does not execute code, and it does not yet provide language-specific project verification.

## VS Code host-persisted backup discovery and recovery manager (adapter v1.8.0)

The Android controller can discover host-persisted backups after an app restart without saving file content or backup IDs to workspace history. Adapter v1.6.0 supports explicit per-project discovery; adapter v1.7.0 adds host-wide metadata discovery across the desktop owner's currently approved project roots; adapter v1.8.0 adds explicitly confirmed per-record export and delete actions. Backup management is a direct user action, not an agent/workflow tool.

- The host exposes `POST /api/control/list-project-file-backups`, separately gated by the default-denied `file-content-write` owner capability and the Android **Edit Project Files** controller grant. The request accepts exactly `adapterId: "vscode"` and `projectPath`, which must resolve inside `RITAV_ALLOWED_PROJECT_ROOTS`. The response echoes `requestedProjectPath` and separately returns the host-canonical `projectPath`; Android requires the echoed value to match the request and binds every listed record to the canonical value.
- The response contains at most 20 metadata entries: backup ID, canonical project path, safe relative path, original and applied SHA-256, creation time, status and `canRollback`. It never includes the backup file contents. The host verifies each manifest, backup file type/size and original backup SHA-256 before including an entry. Only entries for the exact requested canonical project are returned.
- A record is `ready` only while the current project file still hashes to the applied/replacement SHA-256. If the file has changed, the record is `changed` and the Android Restore action stays disabled. Missing/unreadable source files are listed as `missing-or-unreadable` and cannot be restored by the UI.
- Android validates the response adapter/version, exact canonical project path, item count, unique 256-bit backup IDs, relative path safety, SHA-256 formats, timestamps and the host's `canRollback`/status agreement. It stores the list only in transient UI state. To rediscover records after an app restart, the user re-enters the approved project path and refreshes the host list.
- Selecting **Restore Original** opens a second confirmation dialog. The restore request includes the backup ID, expected applied SHA-256 and original SHA-256, and is sent through the existing rollback route. The host again checks the manifest, backup digest, expiry and current file hash immediately before replacement. It refuses to overwrite a file that differs from the applied hash and returns the restored hash after verification.
- The per-project discovery flow remains available on hosts v1.6.0 and newer. Adapter v1.7.0 and newer expose `POST /api/control/list-approved-project-file-backups`, separately gated by the same default-denied `file-content-write` owner capability and Android **Edit Project Files** controller grant. Its request accepts exactly `adapterId: "vscode"`; the host requires at least one absolute configured root, canonicalizes every configured root, and scans the same owner-private backup store with a maximum of 128 entries. A manifest appears only when its recorded project still exists as a canonical directory inside a currently approved root. Projects that disappeared, moved, or are no longer approved are omitted so stale or unapproved paths are not disclosed. The response contains at most 20 metadata records, sorted newest first, with each record project path; it never exports backup bytes. Android validates scope, platform-absolute project paths, IDs, hashes, relative paths and status, then keeps the inventory only in transient UI state. Refresh and post-restore rediscovery preserve the host-wide scope.
- Adapter v1.8.0 adds `POST /api/control/export-project-file-backup` and `POST /api/control/delete-project-file-backup`. Both endpoints independently require the desktop owner's default-denied `file-content-write` capability and the Android controller's **Edit Project Files** grant. Each action accepts exactly the adapter ID, approved project path, safe relative file path, 256-bit backup ID, original SHA-256 and applied SHA-256. The host reopens the selected manifest and data file, checks the project/file binding, retention expiry, regular-file status and original content digest before doing either action; arbitrary backup paths and IDs are never used as filesystem paths.
- **Export Original** requires a second confirmation. The host returns at most one 16 KiB UTF-8 backup after sensitive-content checks; Android independently checks the response scope, backup ID, project/file path, size and original SHA-256 before showing the Android document picker. The content stays in transient ViewModel memory until the user chooses a save destination; it is not written to chat, workspace, workflow history or host audit. Export is refused when the secret-pattern firewall blocks the content. The paired desktop LAN HTTP transport is not encrypted by itself; use a trusted private network or VPN.
- **Delete Backup** requires a separate irreversible-action confirmation. The host removes only the selected verified manifest/data pair and does not change the current project file. If cleanup of the data file is interrupted after the manifest is removed, the inaccessible orphan remains inside the private backup store for the existing retention cleanup. The Android list refreshes after a verified deletion response.
- Neither selected-backup export nor deletion is exposed as an agent/workflow tool. Backup contents, IDs and request bodies are not added to durable workspace history; host audit records only request digests.



## Approved desktop project opening

The paired desktop host supports the `open-project` action for VS Code, Android Studio, IntelliJ IDEA, PyCharm, WebStorm, Rider, Blender, Krita, GIMP, Inkscape, Audacity, Unreal Editor and Godot. Unity Hub remains quick-launch-only. Steam also exposes bounded local library discovery and App ID-based protocol launch, but no game project-open or game-control adapter. This is a project-open action, not a full editor plugin or autonomous project-editing API.

- The Android controller must grant `Workspace Files`; the desktop owner must separately set `file-workspace` in `RITAV_ALLOWED_CAPABILITIES`.
- The desktop owner must set `RITAV_ALLOWED_PROJECT_ROOTS` to existing trusted directories, separated by the platform's native path-list separator (Windows `; `, macOS/Linux `:`). The host canonicalizes both roots and the selected project path, then rejects paths outside every approved root. Symlink escapes are rejected after canonicalization.
- Paths must be absolute and already exist. VS Code/Android Studio/IntelliJ/PyCharm/WebStorm/Rider accept directories; Blender accepts `.blend`; Krita accepts `.kra` or `.ora`; GIMP accepts `.xcf`; Inkscape accepts `.svg` or `.svgz`; Audacity accepts `.aup3` or `.aup`; Unreal accepts `.uproject`; Godot requires a directory containing `project.godot`. VS Code opens the selected folder in a new window; Godot is launched with `--editor --path` so it opens the editor rather than running the game.
- The request is HMAC-signed, timestamp-checked and nonce-protected like other host controls. The host validates the exact adapter ID and uses fixed app arguments; it never invokes a shell or accepts an arbitrary executable or argument list.
- The chosen path is included in the local metadata audit only as a SHA-256 digest, not in plaintext.
- Important boundary: this gate decides which project path Ritav may open. Once started, the editor runs with the desktop account's ordinary OS permissions. It is not an OS sandbox and may access other files permitted to that account. Use a separate OS account/container/VM for stronger isolation.
- The host does not recursively inspect a project's contents or grant arbitrary file read/write operations. Project editing, scene manipulation, game controls and write approvals still require dedicated adapters.
- Before dispatching `open-project`, Android shows a separate trust confirmation. This is an explicit user acknowledgement, not a malware scan or sandbox. Do not open untrusted repositories or project downloads: editor tasks, scripts or plugins may execute with the desktop account's ordinary permissions.
