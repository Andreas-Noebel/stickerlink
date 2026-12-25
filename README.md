<div align="center">
    <img src="./design/icon.svg" alt="App icon" width="128">
    <h1>StickerLink</h1>
    <p>Create <ins><b>animated</b></ins> and static WhatsApp sticker packs from photos, GIFs and <a href="https://7tv.app">7TV</a> emotes.</p>
    <p>
        <a href="https://github.com/Andreas-Noebel/StickerLink/actions/workflows/check.yml"><img src="https://github.com/Andreas-Noebel/StickerLink/actions/workflows/check.yml/badge.svg?branch=main" alt="Status of the check on main"></a>
    </p>
    <p>
        <a href="#how-it-works">How it works</a> ·
        <a href="#animated-stickers">Animated stickers</a> ·
        <a href="#stickers-with-sound">Sounds</a> ·
        <a href="#features">Features</a> ·
        <a href="#installation">Installation</a> ·
        <a href="#development">Development</a>
    </p>
    <img src="./design/sources.png" alt="Photos and GIFs, 7TV, links, other apps and pack files lead into StickerLink, and from there to WhatsApp" width="490">
</div>

## How it works

### From a photo to a sticker

Add images to a pack and edit each one as needed. A pack with at least three stickers can be added to WhatsApp.

<p align="center">
    <img src="./design/flow.png" alt="Add images, cut out, decorate, assign emojis, add the pack to WhatsApp and use it in chats" width="740">
</p>

### From 7TV to WhatsApp

Search the public 7TV emotes and add several of them at once. Animated emotes stay animated and can be trimmed.

<p align="center">
    <img src="./design/flow_7tv.png" alt="Create a pack, pick emotes on 7TV, trim them, add the pack to WhatsApp and use it in chats" width="620">
</p>

### Sharing from another app

Images and links can be shared directly to StickerLink, for example from the gallery or the browser. They are added to an existing pack or a new one.

<p align="center">
    <img src="./design/flow_share.png" alt="Share an image, choose StickerLink, pick a pack, and the image is added to it" width="500">
</p>

### Several stickers from one photo

The same photo can be used for different stickers. Cutting out, borders, texts and drawings can be combined freely.

<p align="center">
    <img src="./design/photo.png" alt="A photo of a cat becomes four stickers: cut out, with a border, with text and with a drawing" width="630">
</p>

## Animated stickers

Animated images stay animated, from the import to the chat. They can be trimmed to the relevant part and played slower or faster. The preview shows every change in motion.

<table align="center">
    <tr>
        <td align="center"><img src="./design/demo_trim.gif" alt="Both ends of an animation are trimmed, then its speed is raised" width="240"><br><sub>Trimming and changing the speed</sub></td>
        <td align="center"><img src="./design/demo.gif" alt="A pack with moving stickers is opened, then one of its stickers" width="240"><br><sub>A pack with animated stickers</sub></td>
        <td align="center"><img src="./design/demo_chat.gif" alt="Two animated stickers are sent in a chat and keep moving there" width="240"><br><sub>In the chat (illustration)</sub></td>
    </tr>
</table>

## Stickers with sound

A sticker can have a sound, which WhatsApp plays when the sticker is tapped. It is taken from an audio or video file on the device. The part to use is selected on a waveform and can be up to 9.9 seconds long. All sounds are adjusted to a similar loudness.

<p align="center">
    <img src="./design/screenshot_sound.png" alt="A part of a sound is selected for a sticker of a dog and played" width="240">
</p>

Sounds require WhatsApp 2.26.48.10 or newer. Older versions show the same stickers without sound.

More of the app is shown on the page with [screenshots](docs/screenshots.md).

## Features

- **Add images:** Use photos and GIFs from the device, images and links from other apps, or more than 200,000 public emotes from 7TV.
- **Edit stickers:** Crop, cut out, rotate or mirror an image. Add a border, texts and drawings, and undo changes.
- **Adjust animations:** Keep only the relevant part and change the speed.
- **Add sounds:** Use a part of an audio or video file as the sound of a sticker.
- **Organise packs:** Sort packs, pin the most important ones to the top and share them with others.
- **Find stickers in WhatsApp:** Assign up to three emojis to a sticker and search for them in WhatsApp.
- **Back up packs:** Save all packs to a file and import them again, including the original images and edits.
- **Customise the app:** Choose a light or dark theme or the colours of the device. The app is available in English and German.

Supported image formats are JPEG, PNG, WebP and GIF. Sounds can be taken from all common audio and video formats, for example MP3, M4A, Ogg, FLAC and MP4. WhatsApp sets some [limits](docs/limitations.md) for sticker packs, for example up to 30 stickers per pack.

## Installation

StickerLink requires Android 9 or newer and an installed version of WhatsApp or WhatsApp Business.

1. Download the APK of the [latest release](https://github.com/Andreas-Noebel/StickerLink/releases/latest). The file ending in `universal.apk` runs on every device.
2. Open the file on the device and confirm the installation.
3. Create a sticker pack with at least three stickers and select **Add to WhatsApp**.

Updates can be installed over an existing version. All sticker packs are kept.

The other files are 3 to 4 MB smaller, but only run on devices with the architecture in their name: `arm64-v8a` for most current phones, `armeabi-v7a` for older ones, and `x86_64` or `x86` for emulators and some Chromebooks.

## Development

The app is written in Kotlin with Jetpack Compose. Building it requires JDK 21, the Android SDK and the NDK, which is used for the WebP and Opus encoders.

```bash
./gradlew assembleDebug
```

## License

StickerLink is available under the [GNU General Public License v3.0](LICENSE). The licenses of the included fonts and libraries can be viewed in the settings of the app.
