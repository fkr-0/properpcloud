# pCloud adapter API

Package: `dev.fkr.properpcloud.source.pcloud`

## PCloudSession

```kotlin
data class PCloudSession(
    val accessToken: String,
    val apiHost: String,
    val userId: Long,
    val tokenKind: PCloudTokenKind = PCloudTokenKind.OAUTH_BEARER,
)
```

Allowed hosts are `api.pcloud.com` and `eapi.pcloud.com`. The token is redacted from `toString` and must remain in a platform credential store.

`PCloudSourceFactory.create(session)` chooses the correct SDK authenticator for OAuth bearer or legacy authentication tokens and returns `PCloudAudioSource`.

## Node IDs

`PCloudNodeIds.folder(id)` and `PCloudNodeIds.file(id)` encode provider type and numeric ID. `parse` rejects malformed and type-confused identifiers. Do not pass raw provider numbers through the core API.

## PCloudAudioSource

The source adapter:

- lists folders through the official Java core SDK;
- filters non-audio files by MIME type or recognized extension;
- maps provider timestamps and sizes into core records;
- resolves a fresh best direct URL for playback;
- exposes provider inspection fields without returning credentials;
- implements verified metadata staging downloads.

## Stream capability resolution

`resolveStream` accepts a stable `pcloud:file:<id>` node identity. Every invocation
reloads that file by its numeric provider ID and asks pCloud for a new direct file
link; signed URLs are short-lived playback capabilities and are never used as media
identity or cached by the adapter. The returned `StreamHandle` carries the link's
optional expiry timestamp and the deterministic playback MIME hint from the shared
`MediaFormatRegistry` (including `audio/webm` for `.webm` audio candidates).

The provider-selected content host may be a temporary CDN host, so it is not pinned
to the regional API hostname. The accepted URL must exactly match a candidate returned
by the authenticated FileLink response; arbitrary caller-supplied HTTPS hosts are not
accepted. The adapter also requires HTTPS and rejects local/address-literal hosts,
URL user-info and fragments before exposing the capability. Do not log or persist
`StreamHandle.url`: it is a bearer-like signed capability. The shared `StreamHandle.toString()` redacts its URL; callers must still never log raw capabilities. `PCloudSession` and legacy authenticator
representations redact account tokens.

OAuth bearer authentication and legacy auth tokens are distinct modes. Legacy
tokens are attached only to HTTPS requests for api.pcloud.com or eapi.pcloud.com;
API parameters are sent in a form body, not the URL. Content capability requests are
passed through without attaching the account token. pCloud file-not-found (result
2009) is classified as item-unavailable. Authentication and access outcomes (results
1000, 2000, 2003 and 4000), server errors (including 5002), and transport failures
remain transient so callers do not destructively skip queue items during recoverable
account or network failures. The current source-neutral failure enum has no separate
reauthentication outcome; callers surface these as transient failures rather than
silently treating them as missing media.

## Guarded playback transport

The provider module owns the pCloud playback redirect proxy shared by both clients.
Signed links stay in memory; the player sees an opaque random route on 127.0.0.1.
Only HTTPS pCloud DNS names on port 443 are accepted, including each redirect hop;
downgrades, foreign hosts, malformed locations and loops fail closed. Only
representation headers (Range, If-Range, validators, Accept and User-Agent) cross
the upstream boundary. Authorization, cookies and arbitrary headers are dropped;
automatic upstream redirects, cookie storage and connection retries are disabled.

The loopback bridge limits concurrent workers to four and queued requests to eight,
closes excess sockets, limits header admission to 15 seconds and the full request
to 30 minutes. Read and connect timeouts also apply. The session owns its routes;
release, logout and session replacement cancel registered reads and upstream calls.
Android releases each route on DataSource close or failed open; the desktop revokes
the current route on replacement, invalidation, stop, process exit or failed load.
Expired/revoked routes and CDN 404/410 return refreshable HTTP 403 rather than
proving that the stable file is missing. Clients preserve the item and position on
exhausted capability recovery. Loopback responses are never cacheable: even upstream
cache directives are replaced with `Cache-Control: no-store`. The relay validates
consistent nonnegative Content-Length fields, sends at most the announced byte count,
and leaves a short read visibly incomplete. HEAD errors and bodyless status responses
never emit a body. Physical-device and live pCloud CDN qualification remain external gates.

## Verified metadata download

`prepareMetadataSource` performs:

1. provider snapshot with size, provider hash, modified time, and SHA-256;
2. download into a non-existing destination;
3. local size and SHA-256 verification;
4. second provider snapshot;
5. revision equality check;
6. return of `PreparedMetadataSource` evidence.

Any failure deletes the destination file.

## Direct login

`PCloudDirectLoginClient.signIn(email, password, region)` returns a sealed `PCloudDirectLoginResult`. Input, response, token, and body sizes are bounded. Cancellation is preserved, network failures are classified, and the supplied password array is overwritten in `finally`.
