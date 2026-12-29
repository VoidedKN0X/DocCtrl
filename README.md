# DocCtrl

**A private, offline viewer for PDFs, e-books and comics.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/DocCtrl?label=download)](https://github.com/VoidedKN0X/DocCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Offline](https://img.shields.io/badge/internet-none-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

DocCtrl reads PDFs, EPUB e-books, comic book archives and pictures. Like the GrapheneOS PDF Viewer it can't go online and never runs the scripts a PDF may carry; unlike it, it also reads e-books and comics, fills in PDF forms and remembers where you were.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks. It's the Android version of [DocCtrl for Linux phones](https://github.com/VoidedKN0X/DocCtrl-Linux), with the same features where Android allows.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/DocCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-book.png" width="200" alt="Book">
<img src=".github/assets/screenshots/2-pdf.png" width="200" alt="Pdf">
<img src=".github/assets/screenshots/3-comic.png" width="200" alt="Comic">
<img src=".github/assets/screenshots/4-recent.png" width="200" alt="Recent">
</p>

## Features

- **Works fully offline.** DocCtrl doesn't have the internet permission and never goes online. Everything stays on your phone
- **PDFs** through Android's own PDF engine (the one the system uses), with **search** ("3 of 27", next and previous), **select and copy text** (long-press a word, drag the handles, or Whole page), **links** inside the document with **Back** to where you were, and web and e-mail links that only open in your browser after you say so (or copy them). Links that would start a program, run a script or open another file are never followed
- **Contents:** the document's outline, **bookmarks** of your own (named, per document) and the **notes** (comments and highlights) people left in the document, in one sheet. Tap a note on the page to read it
- **Go to page** by number or by the document's own page labels (i, ii, A-1, …), **All pages** as small pictures, and a **fast scroller** with a page number pill for long documents
- **Forms:** fill in text fields, check boxes, radio buttons and lists, then **Save a copy**; leaving with unsaved entries asks first. Form scripts never run
- **Password-protected PDFs:** asks for the password; it's never saved
- **EPUB e-books** as reflowing text: headings, paragraphs, lists, quotes, code and pictures, in a serif or sans-serif font at 80 to 175 %, with the book's table of contents, links inside the book, search, text selection and bookmarks. Styles, scripts and anything online in a book are ignored
- **Comic books** (CBZ and CBT) and **pictures** (PNG, JPEG, GIF, WebP, BMP, HEIF and AVIF): every picture is a page, in natural name order
- **Smooth continuous scrolling**, or **page by page** with a sideways swipe. **Pinch to zoom** around your fingers and **double-tap** to zoom in and back; when zoomed in, the part on screen is drawn sharp again. **Fit width** or **fit page**, **rotate** in quarter turns; zoom, rotation and where you were are remembered per document
- **Page colours:** normal, **night** (inverted with the colours' hues kept), **sepia**, or night only while your phone is in dark mode; per document or as the default
- **Presentation mode:** full screen, one page at a time on black; tap or swipe for the next page, the left third to go back
- **Document properties:** title, author, subject, keywords, creator and producer, dates, PDF version, page size (A4, Letter, …), file size, password, web-optimised, form fields, attachments and what the document allows
- **Open with** another app, **Share**, **Save a copy** and **Print** (Android's print service: a printer app or Save as PDF)
- **Recent:** the documents you opened, newest first, with a picture of the first page (or the book's cover), where you were and how far that is. Remove one, or turn recents off entirely (then DocCtrl keeps nothing about what you open). The list is stored encrypted
- **Library:** every PDF, e-book and comic in the folders you add, newest first or by name, with search. DocCtrl can only read the folders you pick
- **Keep the screen on** while reading (optional)
- **Settings backup:** save and restore DocCtrl's settings as a file, in the same format as DocCtrl for Linux (never the PIN, keys, recents, bookmarks or folders; privacy settings only get stricter)
- **App lock** with its own PIN and optional fingerprint unlock, and **Hide in screenshots** / **Hide in recent apps** (both off until you turn them on)
- **English, Dutch, French and German**, following your phone's language
- **Ctrl Tonal look**, shared by every Ctrl app: dark and light, following your phone's dark theme setting, one accent colour per app (DocCtrl's is slate, or your wallpaper's), your phone's own fonts; landscape, tablet and foldable layouts
- **Short vibrations** when you switch tabs, flip a switch or type your PIN; a firmer one after a wrong PIN. They are Android's own touch feedback, which has its setting in Android

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- Permissions: biometrics, only for the optional fingerprint unlock. **No internet, no storage permission** and nothing else to grant: documents come from Android's file picker, the folders you add and other apps' "Open with"
- **Google-free and de-Googled:** no Google Play services, Firebase or other Google libraries, and the app never contacts Google. It works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps).

## Install

1. Open the [latest release](https://github.com/VoidedKN0X/DocCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `DocCtrl-v0.1.0.apk`). The "Source code" zip and tar.gz files are not the app; you don't need them.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your recent documents and settings are kept.

**Automatic updates:** on your phone, tap one of the buttons above.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds DocCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/DocCtrl` in Obtainium by hand.

**Make it your PDF viewer:** open a PDF from your file manager or a download, choose DocCtrl and tap **Always**. To change it later, open your phone's Settings > Apps > Default apps (or the other viewer's **Open by default** page) and clear its defaults.

## Is it safe to install?

- **Open source.** All of DocCtrl's code is in this repo, under the GPL-3.0 licence. Anyone can read it.
- **Built by GitHub, not on a personal computer.** Every release on the Releases page is built by [the build workflow](.github/workflows/build.yml) on GitHub Actions, straight from the code in this repo. Each build also runs the unit tests and checks that the app has no network permission and no Google libraries. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same key.** Android refuses to install an update signed with a different key over DocCtrl, and the CtrlF-Droid repo only accepts APKs signed with this key. The SHA-256 fingerprint of DocCtrl's signing certificate is:

  ```
  D8:1D:D1:9D:4D:5C:7A:0E:B8:7C:BD:26:5A:33:3A:D9:14:19:94:81:AC:29:15:90:91:EA:4B:CC:65:B1:8D:A7
  ```

  Advanced users can check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

**Check a download.** Every release is built and published by GitHub Actions, never on a personal computer:

- The release notes end with the APK's **SHA-256** checksum. Compare it with `sha256sum DocCtrl-vX.Y.Z.apk` (or `Get-FileHash` on Windows).
- Each release APK has a signed **build provenance attestation**. With the [GitHub CLI](https://cli.github.com/), `gh attestation verify DocCtrl-vX.Y.Z.apk -R VoidedKN0X/DocCtrl` proves it was built by this repo's workflow from the tagged commit.
- The signing-certificate fingerprint above stays the same for every release.

**Permissions.** DocCtrl has **no internet permission**: it can't go online at all. It asks for only this:

| Permission | What DocCtrl uses it for |
| --- | --- |
| Use biometric hardware | Optional fingerprint unlock for the app lock. |
| App-internal broadcasts (`com.vknxworks.docctrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so that only DocCtrl itself can send to its own internal receivers. It isn't something you grant and gives no access to anything. |
| Hide other apps' floating windows over the PIN screen | While the lock or PIN screen, or the clear-recents or reset confirmation, is showing, other apps' floating windows (chat heads, overlays) are hidden over it, so nothing can cover or imitate it. No prompt; overlays work as usual everywhere else. |

No camera, storage, location, contacts or notification permission. DocCtrl reads only the documents you open and the folders you add, through Android's own pickers.

See [Privacy](#privacy) for what happens to your data.

## Getting started

- **Recent:** tap the open button at the top to pick a document with Android's file picker. It shows here afterwards; tap it to carry on where you were. The ⋮ button on a document opens it with another app or removes it from the list.
- **Library:** add the folders with your documents (Documents, Download, a books folder) in Settings > Library folders, or with the button on the empty Library tab.
- **Reading:** tap the page to show or hide the bars. Pinch or double-tap to zoom. The page number at the bottom opens Go to page. The ⋮ menu has contents and bookmarks, all pages, fit, page by page, rotate, page colours, presentation mode, Open with, Share, Save a copy, Print and the document's properties. The search button finds text.
- **Selecting text:** long-press a word, drag the handles, then **Copy** (or **Whole page**).
- **E-books:** the ⋮ menu has contents and bookmarks, bigger and smaller text, the serif font and page colours.

Settings and About are behind your profile picture at the top right of every tab.

## App lock

Turn it on under **Settings > Privacy and security > App lock** (tap your profile picture at the top right, then **Settings**). It's off until you turn it on.

- **Its own app PIN** of at least 6 digits, separate from your phone's screen lock. Very obvious PINs such as 111111 or 123456 are refused.
- **Unlock with fingerprint** (optional) only accepts strong biometrics, checked by the phone's secure hardware. Turning it on asks for your app PIN first. The PIN is still needed after the phone restarts and at least every 72 hours.
- **The PIN is never stored.** It's stretched with 600,000 rounds of PBKDF2 and mixed with a key held in the phone's secure hardware.
- **Wrong PINs:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Lock again:** as soon as you leave the app (the default), after 1, 5 or 15 minutes or 1 hour away, or only when the app restarts.
- **Forgot your PIN?** It can't be recovered. The lock screen offers to forget your recent documents, reading places and bookmarks (what the lock protects), reset the settings and turn the lock off; your documents themselves are never touched. If your phone has a screen lock (PIN, pattern or password), it asks for that first, so someone who picks up your unlocked phone can't reset DocCtrl's lock and get in.

**Hide in screenshots** and **Hide in recent apps** (both off by default): the first keeps DocCtrl out of screenshots and screen recordings, the second shows a blank card in the recent-apps view while screenshots still work. With the app lock on, the recent-apps view always shows a blank card.

## Privacy

**Telemetry-free.** DocCtrl has no analytics, crash reporting, usage stats or tracking of any kind. It has **no internet permission**, works fully offline and never connects to the internet. Every build checks that the app has no network permission and no Google libraries.

- **No scripts.** Android's PDF engine has no JavaScript, and DocCtrl never runs a document's scripts, launch actions or form calculations. Links that would start a program or open another file are refused with a message saying why.
- **Nothing is uploaded, scanned or indexed.** DocCtrl reads a document when you open it and keeps only what Recent needs: its name, the page you were on, zoom, rotation, your bookmarks and a small picture of the first page. Turn **Remember recent documents** off and it keeps nothing.
- The recent documents list is stored encrypted on the phone (AES-256-GCM, with a key protected by the phone's secure hardware). That protects the file if it is ever copied off the phone; it works without a PIN and is separate from the app lock. Settings are an ordinary file: they hold nothing about your documents.
- DocCtrl is left out of Android's cloud backup and its phone-to-phone transfer, so nothing leaves the phone.
- Web links in documents open in your browser only after you tap **Open**. The Support, Report a bug, Source code and Licence links on the You page open in your browser, only when you tap them.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/DocCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## What DocCtrl can't do on Android

- **CBR and CB7 comics:** reading RAR and 7-Zip archives needs a native library, which DocCtrl doesn't ship to stay small and simple. CBZ and CBT open; convert others to CBZ.
- **TIFF and JPEG XL pictures:** Android has no decoder for them.
- **Signing PDFs:** signature fields are shown, but DocCtrl can't sign.
- **Book styles exactly:** there's no web engine, so a book's CSS (fonts, colours, page layout) is replaced by DocCtrl's own clean text layout.
- **Your whole Downloads folder in Library:** Android doesn't let apps pick the root of Download as a folder. Add a folder inside it, or open files from Download with the open button.

## How DocCtrl is made

DocCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md), and you can read every line of code here.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/DocCtrl.git
   cd DocCtrl
   ```
2. Build the app and run the unit tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
   On Windows, use `gradlew.bat assembleDebug`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

Or open the folder in Android Studio and press **Run** with your phone connected.

**Dependency verification.** Every library and build plugin download is checked against the sha256 checksums in `gradle/verification-metadata.xml`, and the build fails on any mismatch. When you change a dependency, a plugin or the Gradle version, run the **Dependency verification metadata** workflow (Actions tab, *Run workflow*), check the diff of the file it prints and commit it in the same push.

## Support the project

DocCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). In the app, tap your profile picture: **About** at the bottom of the You page has **Support DocCtrl** and **Report a bug**, which opens the [issue tracker](https://github.com/VoidedKN0X/DocCtrl/issues). Please report bugs and ideas with the [bug report and feature request forms](https://github.com/VoidedKN0X/DocCtrl/issues/new/choose). Starring the repo helps too.

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| **DocCtrl** (this app) | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

DocCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

DocCtrl uses your phone's own fonts; nothing is downloaded.
