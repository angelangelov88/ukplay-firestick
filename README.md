# ukPLAY

A Freely-style TV guide for the Amazon Fire TV Stick. It shows what's on UK channels from
7 days back to tomorrow at first, building up to 30 days back as you keep using it (see
[Where the listings come from](#where-the-listings-come-from)). It opens each programme where it
can be watched: live, or on catch-up in the broadcaster's own app (BBC iPlayer, ITVX,
Channel 4 or Sky News).

Channels: **BBC One, BBC Two, ITV1, Channel 4, ITV2, ITV3, ITV4, E4, Film4, BBC News and Sky News**.

ukPLAY is a personal app, installed on the stick from a PC (it isn't in the Amazon Appstore).
It doesn't stream anything itself: watching happens in the broadcasters' apps, so you need
those apps installed and the usual TV licence. It has no account and no sign-in, and keeps
everything it saves on the stick.

## Contents

- [What's on the screen](#whats-on-the-screen)
- [Remote keys](#remote-keys)
- [Watching](#watching): live, catch-up, greyed-out programmes
- [Programme info](#programme-info)
- [My channels and the channel order](#my-channels-and-the-channel-order)
- [Where the listings come from](#where-the-listings-come-from)
- [Playing a channel inside ukPLAY](#playing-a-channel-inside-ukplay) (optional)
- [Build and install](#build-and-install)
- [Changing it for your area](#changing-it-for-your-area)
- [How the code is laid out](#how-the-code-is-laid-out)

## What's on the screen

- **The top bar:** ukPLAY, which list is shown (All channels or My channels) and the keys
  that change it, then the date, the temperature and the time.
- **The details panel:** the channel, the time and how long is left (or until when it's on
  catch-up), the title and episode, and what OK does for that programme.
- **The guide:** one row per channel and two hours across, like Freely. An orange line marks
  now, and the yellow box marks the programme you're on. Under each channel name is the app
  it opens in. The rows scroll when they don't all fit.
- **Past programmes** are light grey when they're on catch-up, and dark grey when they aren't.

All times are UK time.

## Remote keys

| Key | In the guide |
| --- | --- |
| **▲ ▼** | Previous / next channel |
| **◀ ▶** | Previous / next programme |
| **« »** | The same time a day back / forward |
| **▶❚❚** | Back to now |
| **OK** | Watch: live if it's on now or later, catch-up if it's past (see [Watching](#watching)) |
| **Hold OK** | Open the channel's app |
| **≡** | Programme info: picture and summary (see [Programme info](#programme-info)) |
| **Hold ≡** | The channel menu: My channels and moving channels (see [My channels](#my-channels-and-the-channel-order)) |
| **Hold ▶❚❚** | Switch between All channels and My channels |
| **Back** | Close the info or the menu; otherwise leave ukPLAY |

A "hold" is about half a second.

## Watching

**Live.** OK on a programme that's on now, or later, opens the channel live in its app. For
example BBC One opens straight on BBC One live in iPlayer, and E4 on E4 live in the Channel 4
app. Sky News opens the Sky News app, which starts on its live stream. If the app isn't
installed, its Appstore page opens so you can press Download (for Sky News, a message says to
search the Appstore for it).

**Catch-up.** OK on a past programme opens that episode in iPlayer, ITVX or Channel 4, using
the catch-up link the listings give. Sky News has no catch-up links, so its past programmes
are greyed out. The details panel shows until when it's available.

**Greyed-out programmes** have no catch-up link, often because the broadcaster doesn't offer
them (repeats and bought-in shows, for example). OK says so; **OK again within 6 seconds**
helps you look for it in the app:

| App | What OK twice opens |
| --- | --- |
| BBC iPlayer | iPlayer's search, with the title's first word of 4 or more letters (its links allow no spaces) |
| Channel 4 | The show's page, if channel4.com has one; otherwise the app's start screen |
| ITVX | The app's start screen (ITVX has no search link) |
| Sky News | The app's start screen |

## Programme info

**≡** replaces the guide rows with the chosen programme's picture and full summary, plus any
viewer warning (for example "Contains strong language") and its access services: subtitles,
audio description and sign language. Moving round the guide updates it. **≡** or **Back**
brings the rows back.

The details are fetched from freeview.co.uk when shown. Programmes older than a week may show
"No summary".

## My channels and the channel order

As in the tPLAY app, you can keep a short list of the channels you watch most, and put both
lists in your own order. **Hold ≡** on a channel to open its menu:

| Menu item | What it does |
| --- | --- |
| **★ Add to My channels** / **Remove from My channels** | A yellow ★ marks channels in My channels. New ones go at the end. |
| **Move &lt;channel&gt;** | Moves the channel in the list you're looking at (see below) |
| **Put all channels back in ukPLAY's order** | Only shown in All channels after you've moved one. Press OK twice. |
| **Cancel** | Closes the menu (so do ≡ and Back) |

**Moving a channel:** the channel turns yellow and every channel shows its number in the
list (1, 2, 3…).

| Key | While moving |
| --- | --- |
| **▲ ▼** | Move it up / down one place |
| **« »** | Make it first / last |
| **OK** | Save; a message says its new number |
| **Back** | Cancel, and put it back where it was |

**Hold ▶❚❚** switches the guide between All channels and My channels; the top bar says which
is shown. All channels and My channels each have their own order. The lists, their orders and
which list was shown are saved on the stick, and are still there after a restart. Each stick
keeps its own.

## Where the listings come from

The listings are from the guide feed behind freeview.co.uk's TV guide
(`/api/tv-guide?nid=<network>&start=<UTC midnight>`), which needs no sign-up. One request
per day covers every channel, with each programme's catch-up link. It reloads every hour.

**How far back the guide goes:** the feed only has the last 7 days and tomorrow, so on a newly
installed stick the guide starts with 7 days back. ukPLAY keeps each day it downloads on the
stick for 30 days, so the history grows by a day each day ukPLAY is opened, up to a month
back after about 3 weeks of use. A day ukPLAY wasn't opened within the feed's 7 days stays
missing.

- **Programme details** (≡) come from `freeview.co.uk/api/program?pid=<programme id>`, and the
  pictures from `img.freeviewplay.net`.
- **Live links:**
  - iPlayer on Fire TV takes no web links, so ukPLAY uses the BBC TV app's own link,
    e.g. `https://www.live.bbctvapps.co.uk/tap/iplayer?deeplink=tv/playback/urn:bbc:iplayer:service:bbc_one/live`.
    This is the format the Fire TV's own live guide uses.
  - ITVX uses `https://www.itv.com/watch?channel=…` and Channel 4 uses `https://www.channel4.com/now/…`.
  - Sky News has no link: ukPLAY just opens its app.
- **The temperature** is from Open-Meteo, checked every 15 minutes.

## Playing a channel inside ukPLAY

By default every channel opens in its broadcaster's app. If you have your own stream address
for a channel, such as one from a TV tuner on your home network (an HDHomeRun, for example),
ukPLAY can play it in its own player instead. To set one up:

1. Copy `streams.example.properties` to `streams.properties`. `build.ps1` does this if it's
   missing.
2. Put the address after the channel's `=`, for example
   `bbc_one=http://192.168.1.50:5004/auto/v101`.
3. Build and install again.

That channel's name in the guide then says "plays in ukPLAY", and **OK** plays it there.
**Hold OK** still opens the broadcaster's app.

| Key | In ukPLAY's player |
| --- | --- |
| **▲ ▼** | Previous / next channel that has a stream address, in the guide's order |
| **OK** | Show the now-and-next bar; OK again while it shows pauses or plays |
| **▶❚❚** | Pause / play |
| **≡** | Open the channel in its app instead |
| **Back** | Back to the guide |

Some things to know:
- Only plain HLS (`.m3u8`) and DASH (`.mpd`) streams play. Copy-protected streams don't.
- `streams.properties` is git-ignored. The addresses are built into the APK, so don't share
  the APK.
- ukPLAY doesn't supply any stream addresses.

## Build and install

**Tools.** The build uses Java 17, Gradle 8.7 and the Android SDK, kept in
`%LOCALAPPDATA%\tplay-android-tools` rather than installed system-wide. They're downloaded
by `setup-tools.ps1` from the companion tPLAY Fire TV project
(`..\tplay-firestick\setup-tools.ps1`). Run it once in a terminal, since it asks you to
accept the Android SDK licences. Windows and PowerShell are assumed.

**Build:**

```powershell
.\build.ps1
```

This makes `out\ukplay-firestick.apk`.

**Prepare the Fire TV Stick** (once):

1. Settings → My Fire TV → About: press OK on the device name 7 times to turn on developer
   options.
2. Settings → My Fire TV → Developer options → **ADB debugging**: On.
3. Find the stick's address: Settings → My Fire TV → About → Network.

**Install** (and again after each build):

```powershell
.\install.ps1 <the stick's address>
```

The first time, the TV asks to allow debugging from this PC: choose **Allow** (tick "Always
allow"). ukPLAY then shows under Your Apps & Channels; you can move it to the home row.

Raise `versionCode` in `app/build.gradle.kts` with each release, and always when the icon
changes, as the Fire TV launcher caches app tiles.

## Changing it for your area

- **Region:** the listings are for "Cambs & Beds" (BBC One East, ITV1 Anglia), network
  `64313` in `Guide.kt`. To find your own, open
  `https://www.freeview.co.uk/api/get-network-id?postcode=<your postcode>` and put the number
  it returns in `FEED`.
- **Temperature:** the latitude and longitude in `Weather.kt` (now Huntingdon).
- **Channels:** each channel is one entry in `Channels.kt`, in ukPLAY's standard order. An
  entry has the channel's name, its Freeview service ids, its app and its live link. The
  feed has about 150 channels; channels whose catch-up is in iPlayer, ITVX or Channel 4 work
  fully. A new channel also needs a stream key in `app/build.gradle.kts` and
  `streams.example.properties`.

## How the code is laid out

Kotlin, a plain Android Activity, Media3 ExoPlayer for the optional player. Min SDK 22
(Fire OS 5 and later).

| File | What it does |
| --- | --- |
| `MainActivity.kt` | The guide: drawing, remote keys, the channel menu and moving channels |
| `Guide.kt` | Downloads the listings and keeps them on the stick for 30 days |
| `Channels.kt` | The channels, their apps and live links |
| `Apps.kt` | Opens a channel or programme in its app, the Appstore, and the "OK twice" search links |
| `Info.kt` | Programme details and pictures for ≡ |
| `Favourites.kt` | My channels, both channel orders, and which list is shown |
| `PlayerActivity.kt` | The player for channels with a stream address |
| `Weather.kt` | The temperature in the top bar |
