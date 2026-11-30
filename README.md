# IPTV - Mobile

A lightweight Android IPTV player for the Odia, Bengali and Hindi channels in the configured playlist.

## Features
- Language filters: Odia, Bengali and Hindi
- Categories: News, Entertainment, Devotional and Music
- Channel search and alphabetical sorting
- Live playback powered by AndroidX Media3 ExoPlayer
- Playlist refresh
- Footer credit: **Built with ❤️ by Subhadeep Hazra**

## Playlist
The app currently reads the public M3U playlist from:

`https://raw.githubusercontent.com/subhadeephazra/India-Global-IPTV/main/master.m3u`

The M3U metadata must identify a supported language (in `tvg-language`, `group-title`, or channel name) and one of the four supported categories (in `group-title` or channel name). Unmatched channels are intentionally omitted.

## Build
The GitHub Actions workflow builds a debug APK and publishes it as a workflow artifact and a GitHub Release asset.

## Notes
- This app is a player, not a provider of TV channels. Stream availability and rights depend on the playlist and its providers.
- Some streams may be offline, geo-restricted, or use formats/codecs unsupported by the device.
