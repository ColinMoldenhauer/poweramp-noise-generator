# Noise generator for Poweramp

An Android document provider that shows white, pink and brown noise as audio tracks.
The WAV data is generated on demand, so no audio files are stored.

Each colour comes in two variants:

- **File:** seekable, with a fixed length that you set in the app (hours, minutes and seconds, up to 6:45:47; rescan afterwards).
- **Stream:** endless, fed through a pipe for as long as Poweramp keeps it open. No seeking.
It uses Poweramp's [Track Provider API](https://github.com/maxmpz/powerampapi/tree/master/poweramp_provider_example).

## Use

Install the APK, open the app once, then in Poweramp go to
Settings > Library > Music Folders > Add Folder or Storage and pick "Noise generator".

## Build (Ubuntu/Debian)

    sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
    ./build.sh

The first build creates `debug.keystore`. Keep it: Android only installs updates signed with the same key.

## Release

Push a tag of the form `vMAJOR.MINOR.PATCH` (minor and patch at most 99):

    git tag v1.1.0
    git push origin v1.1.0

GitHub Actions builds the APK and attaches it to a release. It needs the repository secret
`KEYSTORE_BASE64`, holding the signing key (alias `debug`, password `android`):

    base64 -w0 debug.keystore | gh secret set KEYSTORE_BASE64

The cover art is committed; regenerate it with `python3 tools/make_art.py`.
