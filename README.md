# Noise generator for Poweramp

<p>
  <img src="docs/poweramp.png" width="300" alt="Noise tracks with cover art in Poweramp">
  <img src="docs/app-tracks.png" width="300" alt="Track list in the Noise generator app">
</p>

An Android document provider that shows noise as audio tracks: white, pink and brown,
optionally blue, violet, grey and green, plus your own (tilt and frequency range).
White, pink and brown never repeat; the others are seamless 24 s loops.
The WAV data is generated on demand, so no audio files are stored.

Tap a noise's picture in the app to change its cover (colour, waveform or your own image).
You can also record your voice as the waveform; the microphone is only used while recording, and
only the drawn outline is stored.

In the app you choose which colours appear and set a length for each (rescan in Poweramp afterwards):

- **00:00:00 (default):** endless, fed through a pipe for as long as Poweramp keeps it open. No seeking.
- **Up to 6:45:47:** behaves like a seekable file of that length.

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
