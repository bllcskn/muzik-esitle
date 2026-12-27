# Music Sync

[Türkçe](README.md)

Transfers music from your phone to the Android head unit in your car over the phone's personal hotspot. Only songs that are missing in the car are sent.

**[Latest release](https://github.com/bllcskn/muzik-esitle/releases/latest)** · [Changelog](CHANGELOG.en.md)

<p>
  <img src="docs/car.png" alt="Car screen: large SYNC button, target folder and Wi-Fi status" height="330">
  <img src="docs/phone.png" alt="Phone screen: SYNC button, source folder and hotspot status" height="330">
</p>

## Why?

Keeping the music library of a head unit up to date is tedious: you unplug a USB drive, take it to a computer, work out which songs are missing, copy them and plug it back in. Bluetooth doesn't move the files to the car, and it compresses the sound.

With Music Sync, the library on your phone is the reference. Open the app in the car and start syncing with one button on the phone. Missing songs reach the car wirelessly without quality loss, and stay there even without internet access.

## Features

- **Only missing songs are transferred.** Songs are compared by file name, tags (artist and title) and duration.
- **You approve first.** Songs are listed on the car screen, and any of them can be unchecked.
- **Music in the car is kept.** Songs deleted from the phone stay in the car. A song is deleted only if you changed the priority setting, and only after the other version of the same song is in place.
- **You choose the quality.** If a song exists as both FLAC and MP3, either high quality or small size can take priority.
- **Playlists, lyrics and covers too.** Paths in M3U playlists are adjusted to match the car.
- **Resumes where it left off.** If the connection drops, an unfinished song doesn't start over.
- **No cloud.** Files go directly between the two devices, so songs use no mobile data.
- **Made for car screens.** Landscape layout, large icons and large buttons.
- **Turkish and English.** Follows the system language and can be changed in Settings.
- **Updates itself.** New versions are announced, then downloaded and installed with your approval.

## Installation

1. Install the APK from the [latest release](https://github.com/bllcskn/muzik-esitle/releases/latest) on both the phone and the head unit. It is the same file.
2. On first launch, choose whether the device is the phone or the car, and grant the permissions.
3. Choose the source folder on the phone and the target folder in the car.

Android 8.0 or later is required. The app isn't on Google Play, so Android asks for permission to install from unknown sources. Play Protect may warn that the app targets an older Android version. This is intentional: it gives access to the music folder without a special settings screen that some head units lack.

## Usage

1. Turn on Personal hotspot in the phone's settings and connect the head unit to it.
2. Open Music Sync in the car. It starts waiting for the phone.
3. Tap **SYNC** on the phone.
4. Approve the list on the car screen. This step can be turned off in Settings on the phone.

The dots on the home screen show the status: green is ready, red needs attention, gray is unavailable.

If the head unit supports it, a 5 GHz hotspot makes transfers faster. The first sync is best done while parked.

## Settings

Opened from the gear at the top right. Sync preferences are chosen on the phone and apply in the car once connected. The car only has language, target folder and updates.

| If a song exists on both sides | Result |
| --- | --- |
| Keep the car's version (default) | Nothing changes |
| High quality | A lossless file on the phone, such as FLAC or WAV, is transferred and the lower-quality file in the car is deleted. A clearly better file of the same format also takes priority |
| Small size | The compressed file on the phone is transferred and the larger file in the car is deleted. If a lossless file would be deleted, you are asked even when the list is turned off |

An old file is never deleted before the new one has arrived completely and is in place. The priority applies only to files in the selected folder.

## Known limits

- Syncing is one-way: from the phone to the car.
- Android has no official way for apps to read the hotspot status. It may be unavailable on some phones; syncing still works.
- Playlists, lyrics and covers are transferred only if they are inside the selected folder. Cover files must be named cover, folder, front, album or kapak.
- If a playlist with the same name exists in the car, the one on the phone wins.
- Tags aren't trusted for files whose duration can't be read; such a song may be transferred again unless its name and size match exactly.
- Transfers aren't encrypted. While syncing, devices on the same network can access songs in the selected folder, so a password-protected hotspot is recommended.

## Permissions

| Permission | Purpose |
| --- | --- |
| Storage | Reading songs on the phone, saving them in the car |
| Notifications (optional) | Showing sync progress |
| Network and Wi-Fi | Connecting the two devices, checking for updates |
| Installing apps | Installing only the update you approve |

The app needs no account, shows no ads and collects no usage data.

## Development

Plain Java, without external libraries or Gradle.

```bash
ANDROID_HOME=/path/to/sdk ./build.sh
```

Every new version number pushed to `main` is built and released with GitHub Actions. The `deneme` branch tests the app end to end on a virtual phone and a virtual car screen.
