# Security policy

Thank you for helping keep DocCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/DocCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of DocCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

DocCtrl has no server and no internet permission: everything stays on your phone. So these count:

- Any way for DocCtrl to send your data or documents off the phone, or for your recent documents to end up somewhere you didn't choose
- A document that makes DocCtrl run a script, start a program, open another file or go online, or that crashes or hangs it in a way that could be abused
- Ways around the app lock, or protected screens showing up in screenshots when they shouldn't
- Another app on the phone being able to read DocCtrl's data or make DocCtrl do something you didn't ask for
- Weaknesses in the app lock PIN
- Anything that lets someone run code or read files they shouldn't

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
D8:1D:D1:9D:4D:5C:7A:0E:B8:7C:BD:26:5A:33:3A:D9:14:19:94:81:AC:29:15:90:91:EA:4B:CC:65:B1:8D:A7
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
