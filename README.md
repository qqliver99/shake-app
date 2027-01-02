# SHAKE!!

Shake two phones together to swap text, photos, videos, audio and statuses, or to start a Dual.

Eight Duals for two and three games for one, refereed by `public/duals.js`; the screens of Colour Machine, Shake Says and Fizz Up are in `public/games.js`. Disco Moves (`public/dance.js`) works out steps from how fast the phone goes sideways. 7.4 Disco is the same dance for one person (`Solo`).

Speaks 10 languages (Settings → 🌐 Language). The words are in `public/lang/`, one file per language; `npm test` says if one is missing.

## Android app (phone to phone, no internet)
Install `shake.apk` on both phones. The phones find each other over Bluetooth and Wi-Fi using Google Nearby Connections.
Needs Android 7+ with Google Play services. The screens are the same files as the web version (`public/`);
`public/mesh.js` does the matching and `android/` holds the radio, sensor and camera code.

No-shake buddies (`Stay.java`, and "no-shake buddies" in `public/app.js`): the friend has to allow it first. Things wait in an
outbox on the sender's phone until the two phones are in radio range. The background service only runs for people who use it.
`public/camera.js` is the camera and editor. The filters are in `public/filters.js`, painted with WebGL; SHAKE ZERO!! has the same ones (run `node zero/native/table.mjs` after changing the numbers). It also puts the SHAKE!! mark with the sender's address on photos and videos, and the "Viewed on SHAKE!!" clip, with its jingle, at the end of videos. What was made on SHAKE ZERO!! gets that app's mark, clip and jingle instead (`public/zeroend.js`; `node zero/ending.cjs` makes its 3D pictures, and both clips for SHAKE ZERO!!). A hidden label at the end of the file (`public/made.js`) says which app it was made on, so picking it again in either app keeps its mark and ending and adds no second one. Timeline posts stay clean (`clean: true`); `markCopy` adds the mark when somebody saves one. Fonts: Archivo Narrow stands in for Arial Condensed (which can't be bundled freely), and Courier Prime. Both are under the SIL Open Font License.

The Timeline (`public/feed.js` and `public/timeline.js`) is Android only: posts copy between phones that have shaken before, whenever they are close.

The terms and conditions are in `public/terms.js`. Raise `TERMS` there after a change that matters, and everyone is asked to agree again.

To rebuild: open `android/` in Android Studio, or run `gradle assembleRelease` there.
The signing key is not in this repository. Without it the build still works, but comes out unsigned.
Keep `android/shake.keystore` and `android/signing.properties` private and backed up: updates only install over the old app if signed with that key.

The web version below also covers iPhones, but needs a computer or host. The app and web versions can't shake with each other.

## Replies

A reply carries the thing it answers and needs no shake (`answer()` in `public/app.js`). It is only let in when it answers something that really landed with that friend (`gave` in `public/mesh.js`, `answerable` in `server.js`). If the friend isn't close by it waits; if their SHAKE!! is older, it goes in the envelope instead.

Once a reply gets a reply, the whole conversation is one card in Stuff: a chain (`public/chain.js`, and `Chain.java` in `zero/`). Press it for the full-screen chain: yours are dark green, theirs are outlined, a sticker has no bubble, and a status outlines its bubble in its own colour. In ZERO the bubbles are nearly square with no tail.

## Notifications

When SHAKE!! isn't on the screen, `notice()` in `public/app.js` makes them: who it's from with their picture, a preview, and what a tap opens. Android (`Core.java`) adds Reply and React buttons and groups them as Stuff, Timeline and People, which can each be changed in the phone's settings. The Mac shows them while another app is in front, and counts new things on its Dock icon. They still only come from friends close by: there is no server to send any.

## Mac app

`mac/` is SHAKE!! as a desktop app: places on the left, what you're doing in the middle, the envelope always on the right. Spamming fn (or Space) is the shake, and ← → are the moves. It uses the same files as the phone (`public/`), with its own page, styles and words in `mac/page/`.

- `mac/app/lan.js` links Macs to each other and to Android phones (`Lan.java`) on the same Wi-Fi: found by UDP on port 53117, then one encrypted TCP link each. Phones still find other phones by radio. Nothing is sent to the internet.
- Settings can switch the Mac from Wi-Fi to Bluetooth, for networks that keep devices apart. The Mac calls the phone (`mac/page/blue.js`, `mac/app/blue.js`, and `Blue.java` on the phone), and the same encrypted link runs over it. It only reaches phones, and needs OS X 10.10. The phone answers both ways, so it has no setting.
- `mac/app/fn.c` is the small helper that asks macOS whether fn is down, because web pages never hear about it. It never looks at what's typed.
- Two downloads: macOS 11 and newer (Electron 37, Intel and Apple chips), and OS X 10.9 to macOS 10.15 (Electron 3, the last one that runs there). `mac/build.mjs` rewrites the page for that older engine. Under 10.9, `mac/launcher/SHAKE` opens a page saying it's unsupported.
- To rebuild, on Linux: `python3 mac/build.py <work folder> <out folder>` (what goes in the work folder is written at the top of that file).
- It isn't signed with an Apple developer account, so the first time: right-click the app and choose Open (up to macOS 14), or System Settings, Privacy & Security, Open Anyway. `mac/seal.py` finishes the unnamed signature and checks it, because macOS calls an app with a gap in it "damaged".

## SHAKE ZERO!!

`zero/` is a small separate app for Android 2.0 and newer that looks like Android 2.2. The latest version is 1.2. It swaps text, statuses, stickers, pictures, videos, sounds, replies and no-shake stuff with SHAKE!! 7.5.1+ on a phone or a Mac. It also has the Timeline with full-screen reels, all 8 Duals, the 3 games for one, an editor for pictures and videos (text, drawing, filters) and an audio recorder. It has no translations. Its hello says `zero: true`, so both apps show a tiny "a zero user" tag next to the name.

Settings picks how it connects: Wi-Fi (`Lan.java`, the same as a Mac), Bluetooth, or both. Over Bluetooth, Android 4.3+ calls SHAKE!! phones the way a Mac does (`Call.java`), Android 5+ also answers Macs and other ZEROs (`Answer.java`), and older phones reach other ZEROs they're paired with (`Blue.java`). `Shooter.java` is its camera (press for a picture, hold for a video, swipe up to turn it, a zoom switch, and a little bar for flash, white balance and effects), and `Intro.java` is the update video. Its music is `public/intro.mp3`, which isn't in the repository; without it the video is silent.

- It speaks the Mac's language (`Lan.java` in `zero/` does what `mac/app/lan.js` does), because phones with SHAKE!! already listen for Macs. Nothing in SHAKE!! had to change.
- Android 2.0 has no elliptic curves or GCM, so `Curve.java` and `Gcm.java` bring them.
- `Dual.java` is `public/duals.js` and `Feed.java` is `public/feed.js`, in Java, so both apps play by the same rules. `Line.java` and `Reels.java` show the Timeline, `Play.java` the games, `Edit.java` is the editor and `Record.java` the audio recorder (WAV, which everything plays).
- `Film.java` and `zero/native/` put text, drawings, filters and the watermark on videos, which Android couldn't do back then: `film.c` takes a video apart with FFmpeg and makes it again with OpenH264, `fx.c` has the filters. `zero/native/build.sh` makes it for every kind of phone (what it needs is at the top) and has to run before `zero/build.sh`. Old phones get smaller videos, so it doesn't take all day.
- `zero/build.sh` builds it without Gradle; what it needs is written at the top. Everything is compiled against Android 2.0, except `New.java`. Its key (`zero/zero.keystore`, `zero/signing.properties`) is private and not in this repository.
- The buttons, icons and Droid fonts in `zero/res/` and `zero/assets/` are from Android 2.2 and 2.0, under the Apache License 2.0 (`zero/NOTICE.txt`).

## Play on your own Wi-Fi
1. Install Node.js from https://nodejs.org on a computer.
2. Unzip this folder and open `start-windows.bat` (Windows), or run `sh start-mac.command` in Terminal (Mac, Linux).
3. Scan the QR code with both phones, on the same Wi-Fi, and continue past the privacy warning.

If the computer's firewall asks, allow private networks. If an iPhone says "Can't connect", tap the link there for a one-time setup.
Guest Wi-Fi often stops devices reaching each other, so use the main network or a phone hotspot.

## Put it online
Phones only share their motion sensor with `https://` sites, so it has to be hosted.
On Render: put this folder in a GitHub repository, choose New > Blueprint, and pick it (`render.yaml` does the rest).
Any host that runs Node 20+ or a Dockerfile and supports WebSockets also works. Run ONE instance: people and files live in memory.

Then open the link on both phones. "Add to Home Screen" makes it a full-screen app.

## Run it on a computer
    npm install
    npm start      # http://localhost:3000, open it in a normal and a private window
    npm test

## How it works
- A picked file uploads straight away, so the shake has nothing left to send.
- Two shakes within 2 seconds match if the phones are close by (location, or the same Wi-Fi).
- New people confirm each other's name once. After that, shakes go straight through, even when closeness can't be checked.
- Files wait in server memory, and are deleted on landing or after 15 minutes. What you receive is kept on your phone.
- Limits: 50 MB a file, 250 MB in total. Change them in `createApp` in `server.js`.

## The ad
`ad/ad.html` is the 33-second ad, made from real app screens. `ad/make.sh` turns it into a video with the voice, music and sounds. `ad/creepy.html` and `ad/creepy.sh` do the same for the creepy test pattern. `ad/seven.html`, `ad/scenes.js` and `ad/seven.cjs` make the sticker ad for 7.0, with music from `ad/tune.py`. `ad/zero.js` and `ad/zero.sh` make the 40-second ad for SHAKE ZERO!!, and `ad/shake.js` and `ad/shake.sh` the modern one for SHAKE!!, with 3D phones.

## The intro
`public/intro.js` plays once after a big update, and again when the version on the home screen is tapped. Its music, `public/intro.mp3`, is not in this repository; without it the intro plays silently. Put your own 8-second file there to change it.

## shake.html: for someone far away

One file with all of SHAKE!! in it, for two people in different countries. Both open the same file (or the same link) in a browser, and both keep it open.

- `node web/build.mjs <folder with node_modules for esbuild> shake.html <room code>` makes it. The code is 16 small letters and numbers. Whoever has the file can join that room, so files with a code never go in the repository. Without a code, the page makes one and puts it after the `#` in its address; send that whole link.
- `public/far.js` takes the place of the phone's radio. The two browsers find each other through free public MQTT relays (Eclipse, HiveMQ and EMQX) and then connect to each other with WebRTC. If that can't get through, things keep going over the relay, up to 12 MB a file. Everything on a relay is encrypted with AES-GCM using the room code.
- Shakes up to 10 seconds apart count as together. Everything else is the same code as the app.
- It also talks to the apps, once Internet (TESTING) is switched on there with the same code.

### Internet (TESTING) in the apps

Off until someone switches it on in Settings. Each app makes a code of 16 letters and numbers; two people who use the same one find each other. `Both` in `public/far.js` runs it next to the radio for people close by, and close by wins when a friend is reachable both ways. ZERO has its own version in `zero/src/app/shake/zero/Far.java`, which always goes through the relays, as do files up to 12 MB when two browsers can't connect directly. `test/relay.js` is a small relay for the tests.

The same page without a code is in `docs/index.html`, for GitHub Pages (Settings, Pages, branch `main`, folder `/docs`). iPhones need that, as they don't run html files: send the page's address with `#` and the code after it. Build it again after changing `public/` or `web/`: `node web/build.mjs <modules> docs/index.html`.
