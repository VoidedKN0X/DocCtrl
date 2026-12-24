# Changelog

What changed in each DocCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/DocCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.7 (2026-12-24)

Checked on a test phone (Galaxy S9) with test builds of 0.1.6 and this version and made-up documents, without a crash. In 0.1.6, one start in which the key didn't answer put the list away for good, and the next document was saved unencrypted; after the update both were there, encrypted, also when the app was stopped at each step of the change of keys, and the PIN still worked. With a key that doesn't answer or doesn't work, DocCtrl said so above the recent documents and the old list stayed on the phone; what was read after that joined it again when the old key worked. With the PIN's key gone, a new PIN could be chosen after the fingerprint and after the phone's screen lock, and the list stayed. A half typed page number was still there after turning the phone and back. That phone has no separate security chip, so the faults themselves, the fingerprint and the screen lock were imitated.

### Fixed
- **A way back in when a phone update broke the key behind your PIN.** Some phones lose the key behind the PIN when the system is updated, and then refuse the right PIN. DocCtrl now says so, and lets you in with your fingerprint or by resetting the lock with your phone's screen lock; you then choose a PIN again. Your recent documents, bookmarks and settings stay.
- **Your recent documents, places and bookmarks no longer vanish when the phone's secure storage doesn't give the key.** Earlier versions put the list aside after one failed try and started without it. Nothing was deleted: a list that was put aside comes back by itself when the key works, together with what you read since. If the key is really lost, no app can open that list any more; DocCtrl says so and starts a new one.
- **The list is never saved unencrypted any more.** Earlier versions did that when there was no key. A list saved that way is encrypted as soon as there is a key.
- **Turning the phone keeps the page you were on,** and what you were typing.

### Behind the scenes
- The key no longer depends on the phone's separate security chip; a key that still works moves over by itself.
- A document opened from another app waits until the list of recent documents has been read, so its place is always known.
- A save that can't be put in its place no longer removes the copy that was there.

## v0.1.6 (2026-12-23)

Checked before this release was published, with test builds on a Samsung Galaxy S9 without a screen lock and a made-up PDF: updating from 0.1.5 with the app lock on keeps the document under Recent; Cancel on the second question goes back to the PIN with everything still there; after "Delete everything and reset", with the app closed at that very moment, DocCtrl starts fresh. Going to the top was only checked in the code: the test phone had too few documents to scroll. Not tried: confirming a reset with the phone's own screen lock.

### Changed
- **"Forgot PIN?" asks twice before it erases.** One tap on Continue was enough until now; a second question says that it can't be undone.

### Fixed
- **Tap the tab you're on to go back to the top** of its page, in the bar at the bottom and in the side rail in landscape. Until now that did nothing.

## v0.1.5 (2026-12-23)

Checked before this release was published: on a Samsung Galaxy S9 without a screen lock, with a made-up file in the app's storage: a reset with the app closed right after confirming, a reset that was cut off earlier, and updating from 0.1.4 with the app lock on. Not tried: confirming with a phone's screen lock, and a reset with documents in the list.

### Fixed
- **"Forgot PIN?" now lets Android erase DocCtrl's storage in one go**: recent documents, bookmarks, reading places, settings and the lock together. Before, they were deleted one after another, partly in the background, so closing the app at that moment could leave something behind without a lock. A reset that was cut off is finished at the next start. DocCtrl closes when it's done; your documents aren't touched.

## v0.1.4 (2026-12-16)

### Changed
- **Go to page** opens with the keyboard up: type the page and go.
- **Copied text** (a selection, a link) is marked as private, so the keyboard and the clipboard preview don't show it.
- The keyboard is asked **not to learn** from what you type in DocCtrl (searches, bookmark names, passwords of documents). Words it already knows are still suggested.
- Releases are signed with **APK signature scheme v3** as well as v2, with the same key: this installs as a normal update, and it's what would let the key be replaced one day without reinstalling.

### Fixed
- **Large text:** in Recent the date goes to a second line instead of being cut off; the PIN pad's OK key and long values shrink before they're cut; one-line texts end in "…" rather than mid-letter.

## v0.1.3 (2026-12-15)

### Fixed
- A document opened from another app after Android had closed DocCtrl in the background is no longer ignored.
- **Phone on its side:** screens keep clear of the navigation buttons and the camera cutout at the left or right edge.
- **Large text:** the bottom bar shows the selected tab's name only when it fits whole (no "Vi…"); a switch's explanation in Settings is never cut short.

## v0.1.2 (2026-12-15)

### Changed
- The **bottom bar** sits lower, closer to the bottom edge, like the other Ctrl apps.

### Fixed
- **Large text:** the bottom bar's tabs always fit; the selected tab's name shortens if it must.

## v0.1.1 (2026-12-15)

### Fixed
- **Back** tapped twice quickly (or Space on a still-focused Back button) could close the main screen too and leave an empty screen; a second Back while a screen is still closing is now ignored.
- **Opening a document from another app** replaces the document on screen instead of piling up readers, so Back doesn't walk through every document opened that day.
- **Phone on its side:** the reader and other pushed screens use the whole width; the side rail shows on Recent and Library only.
- **Empty Library and Recent** with large text or a short window: the button under the message no longer hides behind the bottom bar, and the message scrolls when it doesn't fit.

## v0.1.0 (2026-12-15)

The first Android version of DocCtrl, the Ctrl series' private, offline document viewer (until now only on Linux phones).

### New
- **PDFs** through Android's own PDF engine: continuous scrolling or page by page, pinch and double-tap zoom with the part on screen drawn sharp again, fit width or fit page, rotation, and where you were remembered per document.
- **Search** in PDFs with every match highlighted, "3 of 27", next and previous.
- **Select and copy text:** long-press a word, drag the handles, Copy or Whole page.
- **Contents, bookmarks and notes** in one sheet: the document's outline, your own named bookmarks, and the comments and highlights in the document. Tap a note on the page to read it.
- **Links:** jumps inside the document with Back to where you were; web and e-mail links ask first. Links that would run a script, start a program or open another file are refused with a message.
- **Go to page** by number or by the document's own page labels, **All pages** as small pictures, a fast scroller and a page number pill.
- **Forms:** fill in text fields, check boxes, radio buttons and lists, then Save a copy. Leaving with unsaved entries asks first.
- **Password-protected PDFs** open after you type the password; it's never kept.
- **Document properties:** title, author, dates, PDF version, page size, password, form fields, attachments and what the document allows.
- **EPUB e-books** as reflowing text in a serif or sans-serif font at 80 to 175 %, with the table of contents, links, search, text selection and bookmarks.
- **Comic books** (CBZ and CBT) and **pictures** as pages.
- **Page colours:** normal, night (hues kept), sepia, or night only while your phone is dark; per document or as the default.
- **Presentation mode**, **Open with**, **Share**, **Save a copy** and **Print**.
- **Recent** documents with a picture of the first page and how far you got, stored encrypted; **Library** of every document in the folders you add.
- **Settings backup** in the same format as DocCtrl for Linux, the **app lock** with PIN and fingerprint, **Hide in screenshots** and **Hide in recent apps**.
- English, Dutch, French and German.
