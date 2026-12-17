# Releases and APKs

## How every release gets an APK

The [Release APK workflow](../.github/workflows/release-apk.yml) attaches an installable APK to every published GitHub Release automatically:

- Trigger: a release is published (tag push alone does not build; publishing the release does).
- The workflow sets up JDK 17 and the Android SDK (platform 36), selects a signing mode, builds the APK, and uploads it to the release as `andive-<tag>-<mode>.apk`.
- The same workflow can be run manually from the Actions tab (`workflow_dispatch`) as a build proof; manual runs upload a workflow artifact instead of a release asset.
- Pull requests that touch the workflow file also run it as a build validation.

## Signing modes

| Mode | When | Signed with | Installable |
| --- | --- | --- | --- |
| `release` | Repository secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD` are configured | Your upload keystore (alias must be `upload`, per `app/build.gradle.kts`) | Yes |
| `debug` | Fallback when the secrets above are absent | A throwaway debug keystore generated during the CI run | Yes, but debug-signed |

Debug-signed APKs install fine for sideloading and testing, but they are not suitable for store distribution, and Android will refuse later release-signed builds as updates over a debug-signed install (different signing certificate). Configure the secrets before publishing a release you intend users to update in place.

## Configuring the release keystore (one time)

1. Create the upload keystore locally if you do not have one:

   ```sh
   keytool -genkeypair -v -keystore upload-key.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -storepass <store-password> -keypass <key-password> -dname "CN=<name>,O=<org>,C=<country>"
   ```

2. Base64-encode it: `base64 -w0 upload-key.jks`.
3. In the GitHub repository, open **Settings → Secrets and variables → Actions** and add:
   - `RELEASE_KEYSTORE_BASE64` = the base64 output
   - `RELEASE_STORE_PASSWORD` = the store password
   - `RELEASE_KEY_PASSWORD` = the key password
4. Keep the `.jks` file in offline backup. Losing it means losing update compatibility for every install made with it.

These secrets are read by the workflow and mapped to the `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables that `app/build.gradle.kts` consumes.

## Publishing a release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` (`defaultConfig`).
2. Push the change to `main`.
3. Create a GitHub Release from a new tag (for example `v1.0.1`) with release notes.
4. Wait for the Release APK workflow on that release; the APK appears as a release asset named `andive-<tag>-<mode>.apk`.
5. Download the asset and verify it installs (`adb install <file>.apk`) before announcing the release.

Note: upstream DeskDive is MIT OR Apache-2.0 and this repository currently has no license file. Add the license text and upstream attribution before distributing builds beyond personal testing.
