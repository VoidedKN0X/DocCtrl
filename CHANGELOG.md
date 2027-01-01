# Changelog

What changed in each DocCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/DocCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.14 (2027-01-01)

Checked before this release was published, with builds shrunk like the released one, without internet, and without a crash. **On a Samsung Galaxy S9:** updated from 0.1.13 with the app lock on, where a wrong PIN was refused and the right one opened the app; a new PIN, with Back tapped twice while it was being saved; the lock off and on again, with restarts; a PDF opened with Android's file page, where the page and a bookmark with a name of its own were kept after a restart; 11 settings changed, kept as well; and its tallest panel, the menu of an open document, in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. **Not tried:** a real fingerprint.

### Fixed
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. DocCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.1.13 (2026-12-31)

Checked before this release was published, with test copies that can't use the internet and made-up documents, and without a crash of DocCtrl. **On a Samsung Galaxy S9,** with copies shrunk like the released one: updated from 0.1.12 with the app lock on, where the PIN was kept; the app lock turned off and on again, each with a restart; pages at the largest text upright, and on their side at the largest and at the normal text. **On an Android emulator:** a document left at page 5 of 12 in 0.1.12 opened at that page after the update; and, with copies that measure every page, German and French at the largest text upright, German on its side at the largest and at the normal text, with the menus, lists and questions open, also those of a form. **Not tried:** a real finger.

**Correction:** the text of 0.1.11 says that "Forgot PIN?" showed its last word in four languages, in normal and the largest text, upright and on its side. For that version the end had not been proven then, and in normal size it had run in English only. It was seen afterwards, with a shrunk copy of 0.1.12, whose question window is the same, on a Samsung Galaxy S9: the last letter and both whole buttons in all four languages, in both sizes, upright and on its side.

### Fixed
- **With large text or the phone on its side, menus and lists at the bottom of the screen scroll to their last row.**
- With large text, the tabs above a document's contents, bookmarks and notes wrap to the next line. Before, the last one had little or no room.
- With large text, titles, names, settings and buttons get more lines instead of ending in dots.

## v0.1.12 (2026-12-29)

Checked before this release was published, on a Samsung Galaxy S9, with test copies shrunk like the released one that can't use the network, and without a crash of DocCtrl: the icon in the list of apps and on the home page, by day and by night, and in Android's themed icons; a PDF and an EPUB opened from Android's file page; updated from 0.1.11 with the app lock on, the PIN was kept, and the lock was turned off and on again, each with a restart. **Not tried:** a real finger, and other home screens than the one of the test phone.

### Fixed
- The app's icon stands whole and in the middle of the round shape that Android cuts out. The corners of the page were cut off there.

## v0.1.11 (2026-12-29)

Checked before this release was published, with test copies shrunk like the released one that can't use the network, and without a crash of DocCtrl. On a Samsung Galaxy S9: updated from 0.1.10 with the app lock on, the PIN was kept; the lock was turned off and on again, each with a restart. On an Android emulator: a comic as .cbt chosen on Android's file page opened (0.1.10 showed it greyed out), as did a PDF and an EPUB; a file of an unknown type gave a plain message; in German at the largest text, the question before restoring settings could be read to its end; in large text, a form's list of 20 choices scrolled to its last one, and a long note scrolled; "Forgot PIN?" in four languages, in normal and the largest text, upright and on its side, showed its last word and whole buttons; the page behind a list followed a change between light and dark. **Not tried:** a real finger, a phone with full storage, and on the Galaxy S9 everything named here for the emulator only.

### Fixed
- Comics as .cbt can be chosen on Android's file page. They were greyed out there. For this, files of an unknown type can be chosen as well; DocCtrl says so when it can't open one.
- With the phone on its side, or with large text, a question uses more of the screen and scrolls as a whole, so that a long one can be read to its end. Buttons that don't fit beside each other stand under each other.

## v0.1.10 (2026-12-27)

Checked before this release was published, on a Samsung Galaxy S9, with a test copy shrunk like the released one and without a crash of DocCtrl: updating from 0.1.9 with a PIN, which still opened it. The settings file, saved to a made-up storage app: written whole, and the same when Android ended DocCtrl behind its file page and the PIN was asked in between. When that app refused to be written, DocCtrl said so, left no file behind, and an older file picked there stayed as it was. **Not tried:** a file that breaks off halfway, a real fingerprint, and a phone that is really full.

### Fixed
- A settings backup that can't be written no longer leaves an empty or half file behind.

## v0.1.9 (2026-12-26)

Checked before this release was published, with test builds shrunk like the released ones and made-up documents, without a crash of DocCtrl. **On a Samsung Galaxy S9, with Android's own file page and its "Overwrite?" answered with OK:** a PDF, an e-book and a comic saved over themselves unchanged stayed the same to the last byte, also a PDF opened from another app; a form of 90 pages, filled in and saved over itself, then filled in on another page and saved again, had both texts and every page right, also after opening it again; a form with a password, filled in and saved over itself, kept its text and still asks for the password; "Cancel" left the original as it was; and saving over another file replaced only that one. With a made-up storage app that breaks off halfway, DocCtrl kept the whole document, asked again after a restart, and saved it somewhere else; a file that refuses to be written stayed as it was. The PIN after the update from 0.1.8, turning the lock off and on again, and Settings, light and dark and with large text. **On a phone with ColorOS, with a made-up file page:** a PDF and an e-book saved over themselves, the PIN after the update, and the PIN page on its side. **Not tried on a phone:** a full phone, a real cloud storage app, a real fingerprint, a setting that can't be saved, and bookmarks that can't be opened.

### Fixed
- **"Save a copy" over the open document itself no longer destroys it.** When you picked the same file again, DocCtrl emptied it before it had read it. Now the copy is complete before the file you picked is touched, and an unchanged document saved over itself is left as it is. A filled-in form saved over itself no longer changes the file DocCtrl is still reading from. When saving breaks off halfway, DocCtrl keeps the whole document, says so, also after a restart, and lets you save it somewhere else. 0.1.8 empties a document that is saved over itself: on two phones a PDF and an e-book were empty afterwards.
- A copy of a comic can replace an existing one. Android's file page showed comics greyed out, and a second copy got a name that didn't end in ".cbz".
- An open document no longer says "No bookmarks" while your list can't be opened. It says that earlier bookmarks can't be shown now, and that they are kept.
- **Turning on fingerprint unlock asks for your app PIN first.** Before, somebody who got hold of the unlocked phone and could add a fingerprint to it could keep a way into DocCtrl.
- A setting that can't be saved, for example on a full phone, says so. The switch only jumped back.
- **The PIN page fits a phone on its side**, with the digits next to the dots. The keys no longer lose their background after a wrong PIN, and a long message that goes away doesn't move them. While a PIN is being saved the page says so, and Cancel and Back wait for it.
- In Settings, the rows with a switch have the same icon tile as the other rows.

## v0.1.8 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones and made-up documents, without internet and without a crash. **Done with taps:** the PIN after the update from 0.1.7 with the app lock on, where the recent document and its bookmark stayed; turning the lock off and on again; "Try again" and "Start over" after damaged settings, which 0.1.7 silently replaced by the standard ones and this version says and keeps; "Forgot PIN?" to the end; and in a PDF, adding two bookmarks and removing one, still right after a restart. **Damaged or blocked with test commands:** the settings; the lock file, where the PIN still worked; and the key of the recent list, busy and lost, where "Recent" said that the list can't be opened, no longer said "Nothing read yet", and the old documents came back beside a new one when the key worked again. **Only in automatic tests:** a full storage, a lock that can't be turned off or reset because nothing can be saved, both lock files damaged, and a bookmark that changes just when the list opens again. **Only read in the code:** the copy of a filled-in form after Android closed DocCtrl, and the export of settings. **Not tried:** opening documents from other apps, a phone that really lost its keys, and a real fingerprint.

### Fixed
- **Settings that can't be read are no longer taken for the standard ones.** DocCtrl says so and lets you try again or start over. Until then DocCtrl hides itself in screenshots and recent apps and remembers no documents, and nothing is written over the damaged file.
- **A damaged lock file no longer turns the app lock off.** DocCtrl keeps a second copy, and your PIN is checked with that. If both can't be read, the app stays locked.
- Turning the app lock off only counts once that is saved. When it can't be, the lock stays on, your PIN keeps working and DocCtrl says so.
- An exported settings file always holds your own settings, also when Android ended DocCtrl while you were choosing where to save it.
- **A copy of a filled-in form is never saved without your entries.** When Android closed DocCtrl while you picked the file, the entries were lost, but the copy was still written and "Saved" shown. Now nothing is written, and DocCtrl asks you to fill in the form again.
- "Recent" no longer says "Nothing read yet" while your list can't be opened. It only says that the list is kept.
- A bookmark you add or remove just when your list opens again no longer costs the other bookmarks of that document.

### Good to know
- While your list can't be opened, an open document still says "No bookmarks", and not that earlier ones can't be read now. They are kept, and join the new ones when the list opens again. A next version will say so there.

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
