# ukPLAY

A Freely-style TV guide for the Fire TV Stick: BBC One, BBC Two, ITV1, Channel 4,
ITV2, ITV3, ITV4, E4, Film4 and BBC News (the rows scroll), two hours across, from up to 30 days back to tomorrow.

- **OK** on a programme on now (or later) watches the channel live. A channel with a stream
  address in `streams.properties` plays in ukPLAY's own player; one without opens live in its
  broadcaster's app (BBC iPlayer, ITVX, Channel 4). If that app isn't installed, the Appstore
  opens on it.
- **OK** on a past programme opens that episode on catch-up in iPlayer, ITVX or Channel 4.
- A greyed-out past programme has no catch-up link. **OK** says so, and **OK** again within 6 seconds finds it in the app: iPlayer opens its search with the title's first word of 4+ letters (its links allow no spaces), Channel 4 opens the show's page if channel4.com has one, and ITVX opens its start screen (it has no search link).
- **Hold OK** always opens the broadcaster's app.
- **Hold ≡** opens the channel menu, as in tPLAY:
  - **Add to My channels** (a yellow ★; new ones go last) or **Remove from My channels**.
  - **Move** the channel in the list shown (all channels or My channels): it turns yellow and
    every channel shows its number; **▲ ▼** move it one place, **« »** make it first or last,
    **OK** saves, **Back** puts it back. The two lists have their own orders.
  - **Put all channels back in ukPLAY's order** (on all channels, once moved; press OK twice).
- **Hold ▶❚❚** switches the guide between all channels and My channels. The lists, their
  orders and the choice are saved on the stick. ▲ ▼ in ukPLAY's player follow the same list.
- **≡ (Menu)** shows the chosen programme's picture, summary and access services (subtitles,
  audio description, sign language) in place of the rows; moving round the guide updates it, and
  **≡** or **Back** closes it. They come from freeview.co.uk's programme details
  (`/api/program?pid=<programme id>`), fetched when shown; pictures from `img.freeviewplay.net`.
- **Left/Right** move between programmes, **« »** a day back or forward, **Play/Pause** back
  to now.

iPlayer on Fire TV declares no web links, so ukPLAY starts its main screen with the BBC TV
app's own link, e.g. `https://www.live.bbctvapps.co.uk/tap/iplayer?deeplink=tv/playback/urn:bbc:iplayer:service:bbc_one/live`
(the format the Fire TV's own live guide uses, from
`prod.ftvpartnercontent.com/bbc/live-tv/v1/config.json`).
- In the player: **▲ ▼** change channel (those with a stream address), **OK** info bar and
  pause, **≡** open the app, **Back** to the guide.

## Listings

From the guide feed behind freeview.co.uk (`/api/tv-guide?nid=64313&start=<UTC midnight>`),
one request per day for all channels; only our five are kept. 64313 is "Cambs & Beds"
(BBC One East, ITV1 Anglia), from `/api/get-network-id?postcode=CB21TN`. The feed has 7 days
back and tomorrow; each day is kept on the stick for 30 days, so the history builds up to a month.

## Stream addresses

Copy `streams.example.properties` to `streams.properties` (git-ignored; `build.ps1` does
this if it's missing) and fill in any channel. Plain HLS/DASH only; copy-protected streams
won't play. The addresses are built into the APK, so don't share the APK.

## Build and install

Uses the Java and Android tools from `..\tplay-firestick\setup-tools.ps1`.

```powershell
.\build.ps1
.\install.ps1 192.168.8.123
```

Raise `versionCode` in `app/build.gradle.kts` when the icon changes.
