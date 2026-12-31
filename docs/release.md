# Release

This file explains how to ship a new version of Dewfall: how versions are numbered, how builds are signed, and how a release reaches users. Follow it for every release.

## Versioning

TODO. When the version tags' pattern is decided, look again at which releases scripts/check_released_schemas.py counts. Today every published release counts, unless its tag starts with "nightly".

## Signing key

Every release APK is signed with one key, the release signing key. Android installs an update only when it is signed with the same key as the installed app. So the same key signs every release, for as long as Dewfall exists ([Sign your app](https://developer.android.com/studio/publish/app-signing#considerations)).

If every copy of the key file is lost, or its password is, nobody can restore the key. No update would install on any phone that has Dewfall. Users would have to uninstall the app, which deletes their data, and install it again.

### Public facts

The maintainer created the key on December 30, 2026. These facts are public, because every signed APK contains the key's certificate.

| Fact | Value |
|---|---|
| Alias | dewfall |
| Owner | CN=Dewfall |
| Key | RSA, 4096 bits |
| Certificate signature | SHA384withRSA |
| Valid | December 30, 2026 to May 17, 2054 |
| Certificate SHA-256, as keytool prints it | `7E:63:15:73:8B:44:D7:DB:D3:05:3C:83:5F:66:1F:F9:30:1F:7D:18:49:E4:73:42:98:68:79:29:15:F5:A4:4B` |
| Certificate SHA-256, as apksigner prints it | `7e6315738b44d7dbd3053c835f661ff9301f7d1849e473429868792915f5a44b` |

The last two rows are the same fingerprint, written in two ways.

### Checking a key file

Only the maintainer runs this, because it needs the key file and its password. keytool comes with the JDK. Replace `<key file>` with the path of the file:

```bash
keytool -list -v -keystore <key file> -alias dewfall
```

Type the password when keytool asks for it, and never put it in the command. The output must show `Entry type: PrivateKeyEntry`, and the `SHA256:` line must match the table. A file with `trustedCertEntry` holds only the certificate, so it shows the same fingerprint but can't sign. If the password is left empty, keytool warns that the integrity of the keystore "has NOT been verified", and the check doesn't count.

### Checking a release APK

Anyone can run this. apksigner comes with the Android SDK build tools, in $ANDROID_HOME/build-tools/36.0.0:

```bash
apksigner verify --print-certs <APK file>
```

It must not report an error, and the `Signer #1 certificate SHA-256 digest:` line must match the table. An APK with another fingerprint isn't signed with Dewfall's key.

### Backups

- Keep the key file at two different online services, in a private folder at each. Never share the folder or the file.
- Never store the password in either of those services, or next to the key file. Then someone who gets into one of them has the file but not the password. The one exception is GitHub's encrypted secrets, described below.
- Keep two copies of the password that don't depend on the same device, and make sure that at least one can be reached without the maintainer's computer. Without the password, the backups are useless.
- Test each copy of the password by opening the key file with it, as in [the check of a key file](#checking-a-key-file).
- After each upload, download the file again from that service, and run [the check of a key file](#checking-a-key-file) on the download. A backup counts only when it passes that check. Both downloads showed the key's fingerprint on December 30, 2026.
- If one service closes or loses its copy, upload the file to another one right away, and check that download too.

The key file and its password never go into the repository, an issue, a pull request or a chat. Don't write down there which services hold the backups, or where the copies of the password are. The release workflow will read the key and its password from GitHub's encrypted secrets, which #78 sets up. Those secrets don't count as a backup, because GitHub doesn't give a secret's value back ([Get a repository secret](https://docs.github.com/en/rest/actions/secrets#get-a-repository-secret)).

### If someone else may have the key

Someone with the key file and its password can sign an app that Android accepts as an update to Dewfall. If either may have leaked, tell the maintainer at once, and publish no release until they decide what to do. Deleting the leaked copy doesn't fix it, because someone may already have copied it.

## Release workflow

TODO. So far:

- If a nightly APK is ever published as a GitHub release, give it a tag that starts with "nightly". Any other published release freezes the database's schema files.
- Never delete a public release or its tag. The [check of released schema files](testing.md#database-migration-tests) learns from GitHub which files phones have.
- The commit of every GitHub release, nightlies included, must hold core/database/schemas/. If one doesn't, GitHub's answer is an error, and the same check says "Can't ask GitHub" on every run, with "Could not resolve file for path". Running it again doesn't help. Ask the maintainer to delete that release if it's a nightly.

## Build flavors

TODO

## Distribution

TODO

## Release checklist

TODO. So far:

- Right after building the release APK, copy its mapping file, app/build/outputs/mapping/release/mapping.txt, and keep the copy with that APK. Every release build overwrites the file, and the hand check below makes more of them. Without the release's own mapping file, stack traces from it can't be read in full. See [Reading a trace from a release build](testing.md#reading-a-trace-from-a-release-build).
- Check the release build by hand, as [testing.md](testing.md#checking-a-release-build-by-hand) says.
- Test the signed release build on a real phone before the first public release. #146 turned on R8 and checked a release build on emulators only.
- Publish the first release whose tag doesn't start with "nightly", even one made only as a test, only while no pull request that changes core/database/schemas/ is in [the merge queue](testing.md#the-merge-queue). Take such a pull request out, and add it again after publishing. Its Checks run may have ended before the release, so it let the change pass. One that enters the queue later gets a new run there.
- If the merge queue is off, run the Checks job again right after that release on every open pull request that changes core/database/schemas/, for the same reason.
