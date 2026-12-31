# WebVirtCloud Companion

Android companion app for [WebVirtCloud](https://github.com/retspen/webvirtcloud): see your libvirt
VMs and control their power from your phone.

Built with Kotlin + Jetpack Compose. Talks to the WebVirtCloud REST API (`/api/v1/`) with an API token
(`Authorization: Token wvc_...`).

## Features (v0.3.1)

- Connect to any panel with its URL + an API token (Profile → API Tokens on the WebVirtCloud web UI)
- VM list with live state, vCPU / RAM, primary IPv4, tags and a search box
- VM detail: state, vCPU, RAM, arch/machine, UUID, autostart, guest agent, title/description,
  disks (bus/format/size/used) and NICs (MAC/network/link state/IPv4/IPv6)
- Power actions, matching WebVirtCloud's state rules: Start, Shut down, Reboot, Force off,
  Suspend, Resume — destructive ones ask for confirmation first
- Auto-refresh (list every 15 s, open VM every 5 s) and pull-free manual refresh
- Built-in console: opens the VM's noVNC / serial console in an in-app WebView; if the panel
  session has expired it shows the panel sign-in page once (with a banner explaining why), keeps
  the session cookie, and offers an "Open in browser" fallback
- Computes tab: hosts (connection/login/tags), storage pools with capacity and usage bars,
  volumes, networks and interfaces (needs a superuser API token)
- Alerts view: faulted VMs (libvirt fault reasons), failed/missing/damaged backups (superuser),
  recent jobs with state filters, progress, error messages and Cancel for cancellable jobs
- Dark UI, adaptive icon, minSdk 26

## Screenshots

![VM list](docs/screenshot-list.png)
![VM detail](docs/screenshot-detail.png)
![Alerts](docs/screenshot-alerts.png)
![Computes](docs/screenshot-computes.png)

## Build

Requirements: JDK 17, Android SDK platform 35 and build-tools 35.0.0.

    echo "sdk.dir=$ANDROID_HOME" > local.properties
    ./gradlew testDebugUnitTest assembleDebug

Release build (requires signing config; see below):

    # ~/.gradle/gradle.properties (or -P flags):
    # WVC_STORE_FILE=/path/to/release.jks
    # WVC_STORE_PASSWORD=...
    # WVC_KEY_ALIAS=webvirtcloud
    # WVC_KEY_PASSWORD=...
    ./gradlew assembleRelease

The APK lands in `app/build/outputs/apk/release/app-release.apk`. If any of the four signing
properties is missing, `assembleRelease` fails with an error instead of producing an unsigned or
debug-signed APK.

## Install with Obtainium

1. Add this repo's URL in Obtainium (`https://github.com/AurumWorksTech/webvirtcloud-companion`).
2. Obtainium picks the APK attached to the latest GitHub release.
3. Open the app, enter your panel URL (e.g. `https://kvm.example.com`) and an API token.
   Create the token on the panel under **Profile → API Tokens**; it is shown once and starts with `wvc_`.

## Notes / limitations

- The API token is kept in the app's private SharedPreferences (not synced, backup disabled).
- Release builds require HTTPS: cleartext (`http://`) server URLs are blocked at the platform
  level (`usesCleartextTraffic="false"`) and rejected with a clear error. Debug builds still allow
  `http://` so the local mock panel works.
- Creating/deleting VMs, snapshots, storage and network management are not in the app yet.
- Console layout fix: Android WebView reports `100dvh` as supported but resolves it to 0, which
  collapsed WebVirtCloud's console container and left the noVNC canvas 0x0 (status green, no
  picture). The console screen injects a small script that pins the container to `window.innerHeight`.
- The in-app console uses a WebView with its own cookie jar: if you are not signed in to the panel
  there, it shows the panel's login page once (the banner says so); after that the console opens
  directly and the session is kept between launches.
- Computes, storage pools, networks and interfaces are only available with an API token from a
  WebVirtCloud administrator (superuser) account; regular tokens still see and control their VMs.
- The backups list endpoint requires a superuser token; regular users see their own jobs only.

## Development

    tools/mock_wvc.py 8787   # tiny fake panel API for testing (token: testtoken)

## License

MIT — see [LICENSE](LICENSE).
