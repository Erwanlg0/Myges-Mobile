# Studly for iPhone and the web

The PWA reads the MyGES profile, weekly agenda, grades and absences. It loads
the selected section on demand. Only the application files are cached offline.
A reload or leaving the page ends the local session. Logging out of Studly
does not revoke the Kordis token or clear a browser login at Kordis.

## Build and test

Use the repository's Android build environment and Node.js. From the repository root run

```sh
./gradlew :shared:pagesZip :app:testDebugUnitTest :app:lintDebug
node --test web/test/studly.test.mjs
```

On Windows use `gradlew.bat`. The output is `shared/build/pages/` and the
archive is `shared/build/distributions/Studly-PWA.zip`. Use the
contents of that folder as the static site artifact for GitHub Pages or another
HTTPS host. Keep all files together under the same base path. Serve `.mjs` as
JavaScript. The source folder alone lacks the generated Kotlin modules and icon.
No deployment or CI change is included. Bump the service worker cache version
in `public/sw.js` when shipping updated files.

Open the deployed URL in Safari, use Share → Add to Home Screen, then sign in
from the installed app. For local checks, use a static HTTP server on localhost
with the generated directory as its root. The OAuth flow requires HTTPS.

## MyGES sign-in

The public client follows the Kordis mobile OAuth flow documented in the
[community API notes](https://github.com/SebPautot/myges-documentation/blob/main/README.md).
The documented mobile callback cannot return a session to a static website.
Kordis must allow the exact HTTPS callback for the client and accept the site
origin for API requests. For the default GitHub project URL these values are

- Callback `https://erwanlg0.github.io/Myges-Mobile/` including the trailing slash
- Origin `https://erwanlg0.github.io`
- Public client `skolae-app`, response type `token`, state returned unchanged

A successful API preflight does not confirm OAuth registration. Verify the
redirect with the provider before distributing the app. Use a dedicated origin
if unrelated sites share the same GitHub Pages origin. The client never asks for
a school password. Authentication takes place on Kordis. The web client checks a
one-time state, clears the fragment and keeps the access token in memory.
Existing personal tokens can also be entered directly on the trusted HTTPS
site. Never put credentials or tokens into source files, URLs, logs or issues.

If the provider refuses the callback or the browser switches to a different
storage context, sign-in fails. Do not disable state validation. Prefer an
authorization code with PKCE when a compatible web client is available.

## Multiplatform

`shared/src/commonMain` contains the weighted grade accumulator and the
continuous assessment / exam rule. Android consumes the JVM target. The web
adapter in `jsMain` exposes the same calculations to JavaScript. On macOS with
Xcode, build the static framework with
`./gradlew :shared:linkDebugFrameworkIosSimulatorArm64` or
`./gradlew :shared:linkReleaseFrameworkIosArm64`. A native iOS interface,
account storage and networking adapters are still separate work.
