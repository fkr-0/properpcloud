# First run

## Choose a library

On Android, first run shows **No library connected**. Connect pCloud directly or configure the optional server catalog before browsing; the production Android app no longer contains a fabricated demo library.

On Linux, a saved pCloud session is restored first. If no session is available, the login dialog is offered on startup. Cancel to use a local folder or leave the library disconnected. The generated-WAV source is reserved for explicit diagnostic smoke tests, not normal app use. Fresh profiles start with one Library tab at the source root.

## Connect pCloud

1. Choose **Sign in with browser** (Linux) or OAuth (Android).
2. Sign in on the official pCloud page and grant access. Complete any additional verification there.
3. Return to properpcloud once the callback completes. The app uses the region returned by pCloud.

For Linux developer setup, register the exact redirect URI **http://127.0.0.1:53683/** in the pCloud application's Redirect URIs, and enable the client-side token flow. The release includes only the public application ID, never the client secret. The loopback listener runs only during sign-in. If the callback is not registered, pCloud may reject authorization before login.

Password sign-in remains an explicitly labelled fallback. Select the account region manually only in this fallback. The password is not stored; the returned session token is stored in Android encrypted storage or Linux Secret Service. See [Accounts and security](accounts-and-security.md).

## Confirm the account region

Selecting the wrong region commonly produces a provider rejection even when the credentials are correct. The application never silently retries credentials against both regions.

## Recommended initial settings

- Sorting: **disc and track, then natural filename**.
- Folder playback: direct children for albums; recursive for audiobook or podcast trees.
- Resume: keep the default smart rewind so speech resumes with context.
- Metadata: inspect first; do not enable write operations until the proposed backup and rollback path is understood.
