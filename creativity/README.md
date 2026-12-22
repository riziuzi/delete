# Creativity

Design explorations for Bamboo, kept exactly as they were shown: each page, every frame and every inspiration image
it used (with credits). Open the `.html` files in a browser; they only use files next to them.

## Schedule on the home screen

How to show the day's schedule around the floating island, lightly and transparently.

| Round | What | Page |
|---|---|---|
| 1 | Seven concepts (orbital ring, sun path, island ring, hanging lanterns, session pods, bamboo stalk ruler, sky strata) and two extras | [round-1.html](schedule-on-home/round-1.html) |
| 2 | Drill-down of the favourites, with art inspiration (Akari, Gifu, kasumi, sundials, incense clocks…) and more features | [round-2.html](schedule-on-home/round-2.html) |
| 3 | **Lantern sky**, built in the app: lanterns on the bamboo arc that untie and float away as sky lanterns when a block ends. Six lantern traditions in one lantern | [round-3.html](schedule-on-home/round-3.html) |

Round 3 lives in the app under ☰ → Lantern sky. Its code is in
`bamboo/src/main/java/com/riziuzi/bamboo/ui/lanterns/`, and the frames on the page are rendered from that code by the
`LanternFrames` test (run it with `PLANT_FRAMES=<dir>`). The generator scripts for every round are in
`bamboo/design/schedule/`.

Image credits: [inspiration/CREDITS.md](schedule-on-home/inspiration/CREDITS.md) (round 2),
[inspiration-lanterns/CREDITS.md](schedule-on-home/inspiration-lanterns/CREDITS.md) (round 3).

## Final home

[final-home/index.html](final-home/index.html): the final home screen. The lantern arc (or the Saturn ring) on the
home, one plant per focus session, the press-and-slide timer, the plant sheet and the one-second dive into the
ground. [REQUIREMENTS.md](final-home/REQUIREMENTS.md) lists every line of the brief, ticked only when checked. The
frames are rendered by the `HomeFrames` and `SheetFrames` tests (run them with `PLANT_FRAMES=<dir>`).

## Check-in art

[check-in-art/index.html](check-in-art/index.html) is round 1 of the dark (AMOLED) voice check-in. It has:

- the 20 measured steps for Forest-like light, shade and ground, with what build 42 already does
- the sentence starter (the verb comes from the tag, so it also works for coders)
- ten artworks for mood, from Tōhaku, Whistler, Kiyochika, Hotaru-gari, Nainsukh, Friedrich, La Tour, Hiroshige / ensō, Liang Kai and Van Gogh, each with its meaning, what to borrow and a wireframe
- Turrell, Rothko and teamLab, described only
- a live canvas demo of the recommended blend ("Lamp and fireflies")

The images are public domain, from Wikimedia Commons, in `check-in-art/img/`.

## Round 2 test pages

[round-2/index.html](round-2/index.html) gives each open issue its own test page; nothing goes into the app until it's approved:

- check-in art round 2: Pahari night, Facing the moon, Ensō circle, Splashed ink and Starry swirl, each live and detailed
- voice: the English default, Settings › Voice, and 10 Utho features to pick from
- the fixed-needle timer ruler, the timer options sheet in symbols, the start sound with the move into focus
- the Saturn ring of stones, quiet nap/sleep, the notification cut, the night check, and the rest widget

Choices are kept in the browser, and "Copy my picks" puts them on the clipboard. `?t=8` starts the animations 8 s in, for screenshots.

## Round 3: the real screens

[round-3/index.html](round-3/index.html) draws every round-2 pick as the real interface, on frames rendered from the app's own Compose code (`round-3/real/`):

- the check-in: Starry swirl, refined (brush-dab halos, S-swirl ribbons, a cypress of flame strokes) and the week of skies
- the timer: the fixed needle with flick, buzz and a soft click; the options sheet without the leaf chip, with Stopwatch / Timer labels
- the start sound: four softer singing bowls over the real start frames
- the Saturn ring on the real home, nap/sleep with the arc kept and two-step symbols, and a hold-to-end ✕
- notifications on a lock screen, the night check with Check today, Settings › Voice, and the widget with today's %

Each page has comment boxes; the copy button gathers picks and comments from every page. `kit.js` has `plate`/`patch`, which paint over parts of a real frame.

## Round 4: three revisions

[round-4/index.html](round-4/index.html) has the three items from round 3 that needed changes. The rest of round 3 is in the app.

- the rest widget at 1×1: On with a pinhole % at its top-left (two buttons, or one that flips; with or without a ring)
- Check today: five fonts for the heard words, between the app's Roboto and the check-in's Cormorant
- the morning push-ups with the camera back: the feed inside the bubble, or full screen, both with the pose dots

## Round 5: listen, look, pick

[round-5/index.html](round-5/index.html) has what round 5 asked for. The fixes are already in the app (Off stops everything until On, the grove alarm, the silent quiet minute, no end button on the push-ups, smooth dots, "Bring the light", Voice inside Settings, test things in light red).

- sounds: 50 YouTube recordings in three groups (alarm birds, the bamboos that join in, the sound under it), each to include (＋) with one default (★); the app will carry free-licence recordings that match
- push-up dots: 10 overlay styles from fitness apps and 5 from painters, all animated, next to the raw and smoothed points
- the lantern arc: 10 gestures, each animated
- 5 + 5 wireframes (UI designers and painters) for Night check, Check today, Schedule, Settings (with the alarm sound picker), Desk photos (with the plan for stats and opt-in photos), the side panel, and the home's bubble and background
- Habit Analytics: what it shows now (keep, move, drop) and 16 things it could show; designs come next round

`wf.js` draws the small wireframe phones and the page of ten (`WF.page`); `kit.js` gained `pick`/`saved` for pages with their own pick buttons.

## Round 6: moving wireframes, the logo, and the sounds in the app

[round-6/index.html](round-6/index.html). The app now has the picked alarm sounds (free CC0 recordings from Freesound that match the YouTube picks), the picker in Settings, and the new side panel.

- sounds: every file the app plays, with its source and a sped-up demo of the whole alarm growing; ✕ removes one (the gallery serves them from `bamboo/src/main/res/raw` at `/raw/`)
- Night check: zoom into the half hour, then the cards, swipe, and back; floating lanterns
- Schedule: calendar and line with a switch, pinch out to the dial
- Settings: along the lines of round 5's 1, 2 and 4
- Home: what makes Forest's circle feel good, then ten bubbles (canvas, animated, noon / focus / night)
- App logo: ten icons on the 108 dp adaptive canvas, in four masks, light and dark, on a home screen

`flow.js` animates the wireframes step by step, with a finger for taps, drags and pinches (`?step=N` freezes them). `kit.js` sends picks and comments to the gallery server (`POST /picks?round=r6`) whenever a page is open, so nothing has to be pasted.

## Round 7: every pick from rounds 5 and 6

[round-7/index.html](round-7/index.html). The app now has round-6 Schedule design 5 (the line opens into the calendar, with a pinch to the dial), Settings design 2 (three cards that open), the push-up screen from round-5 picks 3, 4 and 6 with a soft click per rep, desk photos that stay until they are selected and deleted, and the sound changes.

- Check today: chats on the lines of 1 and 3, with design 2's banner
- Habit Analytics with Desk merged in: summary, then each day, then the weeks (large phones)
- Alarm: a moving shishi-odoshi drawn on canvas; tap a phone to hear the real knock
- Lantern arc round 2: one clickable prototype, five rises after a block, five undo symbols for a skip, and the issues
- Night check: the motion of round-6 designs 1 and 2 in the style of 7, by evening and by day
- Home: skies, suns, moons and stars through the day (a time slider and `?h=`)
- App logo: ten new icons, all named Bamboo
- sounds: five winds for focus, five mic pairs and three push-up clicks, served from `round-7/snd/` (CC0, Freesound)

Picks go to `POST /picks?round=r7`.

## Round 8: the round-7 picks, every page with a day | night switch

[round-8/index.html](round-8/index.html). The app now has Check today design 2 ("Each block is a chat"): the day's banner, today's blocks as a list of chats, and a thread for each block.

- Alarm: the full push-up workflow (camera gate, picks 3/4/6, zZ, Bring the light, the grove), a shared workflow map and lanes, and each of the 10 designs step by step
- Lantern arc: the full wireframe on one phone, with rise 3 (depth) and undo 2 (the empty string is the undo button)
- Day and night: replaced in round 9 (`day-night.html` now forwards there)
- Night check: design 1 in the app's own palette
- Habit Analytics: the plan for Day · Week · Month with the weekly highlights (tabs, story, empty states, data sources, phases)
- Home: 10 UI ideas for two moving things (the sun and the now light) on one arc (`?h=` sets the hour)
- Sounds: every sound in the app (real or made by code), brightness and loudness bars, ten soft real focus loops and real one-shots in `round-8/snd/` (CC0, Freesound)
- App logo: ten variations of "the b is a stalk"

`kit.js` adds the day | night switch (`?theme=day|night`, kept in localStorage) and `theme.css`. Picks go to `POST /picks?round=r8`.

## Round 9: the alarm's opening, a clear lantern arc, and the real screens in both looks

[round-9/index.html](round-9/index.html). Phone first: one stylesheet (`r9.css`), nothing pinned while you scroll, every page checked at 390 px wide.

- How the alarm opens (`alarm-open.html`): the camera stays off until the push-up tap, goes quiet while it sees a face, and the sound comes back slowly when the face is gone. Includes a sound-over-time chart and 10 simple first screens (5 UI, 5 art), each with a live phone and four stills
- Lantern arc (`lantern-arc.html`): the same 15 steps, drawn large in the app's lantern style, one section and one canvas per step, over the real home render
- Every screen, day and night (`day-night/`): a hub and 14 pages. The pictures are real renders of the app's composables in both looks, made by the `LookFrames` test (`PLANT_FRAMES=<dir> ./gradlew :bamboo:testDebugUnitTest --tests "*LookFrames"`, `LOOK_ONLY=a,b` for a few screens), saved as WebP in `day-night/img/`

The night look lives in the app's code (`AppLook.night` in `ui/Theme.kt`, `dayNight(day, night)` for a screen's own colours); there is no switch for it in the app yet. Picks go to `POST /picks?round=r9`.

## Round 10: everything in one place, and edit any page

[round-10/index.html](round-10/index.html) lists every request from round 5 on, each with how it looks: the real app
screen if it is built (the `LookFrames` renders in `round-9/day-night/img/`), or the final look if it is not. Every item
has **Close ✓** (it's right; for a final look, "build it") and a comment box. Nothing is built until it is closed.

- The alarm, final look (`alarm.html`): Sun on the horizon drawn as the real screen, one 30-second film with steps
  (rings, the sun calls with a hop and a hand, tap, the camera opens out of the sun, a whisper while it sees you, back
  over a minute when you walk away, ten push-ups with the ring, lines and glow, the sun rises, the home), each moment in
  its own section, four ways to make the tap obvious, the zZ and dark-room paths, and the sound chart. `?at=12.5`
  freezes the film at a time
- Lantern arc on the full screen (`lantern-arc.html`): the 15 round-9 steps drawn over the real home render, with the
  real arc painted away and the bubble kept
- `img/`: stills of both pages and of the round-8 designs still waiting for a pick, day and night

`notes.js` (in this folder, loaded by every round-8, round-9 and round-10 page) adds **✎ Edit** to the top bar: every
text becomes editable, "＋ note" appears under each heading, and `[data-item]` blocks get their Close button and comment
box. It saves as you type to the gallery server (`POST /notes?page=…`, one file per page in `_gallery/notes/`, every
save also appended to `_gallery/notes/_log.jsonl`) and to the browser, and reapplies the changes (marked in yellow)
when the page opens. The server now merges picks instead of overwriting them, so picks from two devices both stay.
Picks go to `POST /picks?round=r10`.

## Plant wireframes

[plant-wireframes/index.html](plant-wireframes/index.html): low-fidelity wireframes of the plant screens.
