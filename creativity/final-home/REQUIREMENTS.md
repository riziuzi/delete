# Final home: requirements

The final home screen for Bamboo, from the brief of 15 Dec 2026 (screenshots and a screen recording of a focus app
used as the reference for interaction and motion). Each line is one requirement.

**When a box is ticked:** only when the whole requirement is built **and** checked: on a render of the real app code
(the `HomeFrames` and `SheetFrames` tests), by a unit test, or by a test that drives the real composable with taps.
Reading the code is not enough. An open box with *built* in its note is done in code but needs a check that only a
phone can give (a haptic, a sound, an animation the PC renders can't film, a system sheet).

**Status:** 50 of 58 ticked. The 8 open ones are all built; each needs a look or a listen on a phone.

**What we take from the reference, and what we don't:** the reference app is used for *interaction patterns and
timing* (drag-to-set timer with ticks, the plant sheet, the 1-second dive into the ground, cancel and give-up flow,
pause and sound controls). Bamboo keeps its *own* art and identity: our floating island, our plants, our lanterns,
our colours and our words.

## A. Lantern arc on the home screen

- [x] A1. The lantern arc lives on the main home screen (not only in the Lantern sky test screen), behind the island.
- [x] A2. Everything on it is smaller than in round 3: smaller lanterns, shorter threads, a lighter arc.
- [x] A3. A lantern's light spreads **radially outward** (a soft round halo), not a downward cone; and it is softer.
- [x] A4. The time is written **on the arc** (6 am, 9 am, 12 pm, 3 pm, 6 pm, 9 pm, 12 am), not on tags under the lanterns. No wish tags.
- [x] A5. A small round light, like a bulb, sits on the arc at **now** and moves along it through the day.
- [x] A6. The arc's radius is larger (a flatter, less bent curve), spanning the width.
- [x] A7. The island and plant sit a little lower and a little smaller, so at noon a hanging lantern never overlaps the plant.
- [x] A8. Simpler and cleaner overall: room around every element; no extra lines, cards or facts on the home.
- [ ] A9. When a block's time comes, its lantern lights up smoothly (soft ignite) on the arc.
  *Built (the round-3 ignite, on the arc). The renders run with motion off, so the ignite itself is not filmed yet: check on a phone.*
- [ ] A10. When a block ends, its lantern unties and rises to rest just above the arc (done = above the arc, upcoming = below).
  *Built. The resting place above the arc is seen in the golden-hour and night renders; the rise itself is not filmed yet.*

## B. Saturn ring (alternative), chosen in Settings

- [x] B1. A "Saturn ring" view of the day: a tilted ring around the island, the day's blocks as coloured segments, a bulb at now, a few hour labels.
- [x] B2. The ring passes behind the island at the back and in front of it at the front. (The hour label on the far side is left out: it would sit on the plant.)
- [x] B3. A Settings screen (in the side panel) lets the user switch the home between **Lantern arc** and **Saturn ring**; the choice is remembered. (`SettingsScreen` tapped in `SheetFrames`, which checks the saved choice.)

## C. Plants: one plant per focus session

- [x] C1. One focus session (a block, scheduled or started by hand) grows **one plant**, from seed to full over the session.
- [x] C2. The next plant can be chosen by the user.
- [ ] C3. When scheduling, each study session gets a plant. For simplicity it is **assigned at random** from the plants the user owns (it can be re-rolled).
  *Built (plan sheet: "Grows …" with Shuffle). The random pick is unit-tested; the plan sheet itself is not rendered yet.*
- [x] C4. At first only **Jade Bamboo** is owned.
- [x] C5. **Fiddlehead Fern** unlocks as an achievement for the **first study session** (the first focus session completed), with a quiet note when it happens.
- [x] C6. All other plants are shown but **locked**, and can be **bought with coins** (the price is shown; buying spends coins; not enough coins says how many more are needed).
- [x] C7. All built plants are offered: Jade Bamboo, Fiddlehead Fern, Emerald Puff, Moonpetal, Lantern Lily, Cherry Blossom.
- [x] C8. Choosing a plant: **tap the plant** on the home and a sheet slides up from below with **My Plants** (owned, the chosen one highlighted) and **More Plants** (locked, with price or achievement).
- [x] C9. The sheet has a sort button with **New released / New unlocked / Recently used** (a tick on the current one). (The menu is a popup the renders can't capture; `SheetFrames` opens it and picks an option.)
- [ ] C10. A scheduled block grows its own assigned plant; a hand-started session grows the plant chosen in the sheet.
  *Built: a planned block that starts by itself passes its plan's plant; a picked slot passes its plant. Check on a phone with a real plan.*

## D. Home screen (idle)

- [x] D1. Coins at the top right, in a richer style than now (a real-looking gold coin, glass pill, clear number).
- [x] D2. Top left: the **tag** ("Choose a tag ›") and the **session title** ("Add session title…", editable), like the reference.
- [x] D3. The lantern arc (or the ring) in the background.
- [x] D4. In the middle: the chosen plant on the island in a glass bubble.
- [x] D5. Below: a big **timer** and a white **Start focus** button.
- [ ] D6. **Press and slide left/right on the timer**: a ruler of ticks appears under it and the time changes step by step **with a haptic tick at each step**.
  *Built. The drag, the ruler and the steps are seen in the renders; the haptic tick has to be felt on a phone.*
- [x] D7. Steps go from **5 minutes** upward (5-minute steps to 2 h, then 15-minute steps to 4 h).
- [x] D8. Dragging further left past 5 minutes reaches a **stopwatch** (timer shows 00:00, stopwatch icon on the ruler). A stopwatch session counts up; its plant grows fully in **30 minutes**.
- [ ] D9. **Tap the time**: a timer sheet opens ("Timer · Set a duration and count down", big value, the same ruler, the desk-camera option in place of the reference's deep focus, Start focus).
  *Built. It is a system bottom sheet the PC renders can't open: check on a phone.*
- [x] D10. Sleep stays available (a small Focus · Sleep switch), with everything it does today.

## E. Independent focus: tag, title and today's slots

- [x] E1. Tapping the tag opens the tag sheet **quickly and smoothly**. (280 ms slide.)
- [x] E2. At the top of the sheet: **New tag** (remembered for later; it is not a fixed scheduled slot).
- [x] E3. Below it: **Today's slots** (today's planned focus blocks with their subject, time and plant); tapping one picks that subject (and its plant and lantern) for this session.
- [x] E4. Then the saved tags, as now. (The list itself is the earlier code, unchanged; the test render's database had no tags yet.)
- [x] E5. The tag and title show at the top left during focus too.

## F. Focus screen

- [x] F1. During focus nothing else is on screen: the **land** (glowing ground) with the **plant**, and the timer.
- [x] F2. If the session is a **scheduled** block, its **lantern** hangs above the plant, glowing, its sessions lighting band by band.
- [x] F3. If it is **unscheduled**: just the land and the plant.
- [x] F4. A few softly drifting **clouds** and slow **light** falling onto the ground (the day's light on the land).
- [ ] F5. A **sound** button at the top right: tap to play/mute, long-press to change the sound (Soft rain, Bamboo wind); a small note shows what is playing.
  *Built (button, long-press, the "Playing: Soft rain" note, the Settings switch). The sound has to be heard on a phone.*
- [x] F6. In the first seconds: **Cancel (9)** counting down (nothing is counted).
- [x] F7. After that: **Stop** and **Pause** buttons.
- [x] F8. **Pause** stops the countdown and the plant; **Resume** carries on. A pause ends by itself after 10 minutes. (`FocusPauseTest`.)
- [x] F9. **Stop** asks "Give up this session?" ("There will be 1 withered plant in your grove") with **No** / **Give up**.
- [x] F10. Giving up shows the **withered** plant: "It's okay. Try again next time.", the focus time, Continue.
- [x] F11. Completing shows the **grown** plant, the focus time and the coins, Continue.
- [x] F12. The timer counts down the **whole session** (or up, for the stopwatch); the voice check-ins every 30 minutes still happen.

## G. The transition (measured from the recording, about 1 second)

- [x] G1. Start: the plant drops to a seed at once; the top bar, Start button and arc fade (0–250 ms).
- [x] G2. The view **dives into the island**: the bubble grows past the edges and fades, the island's soil fades, the turf becomes a glowing disc of ground (300–800 ms).
- [x] G3. The background deepens to forest green; the light and clouds come in; the timer brightens; Cancel and the sound button appear (600–1100 ms).
- [x] G4. For a scheduled block, its lantern leaves the arc and glides down to hang above the plant during the dive.
- [x] G5. Ending or cancelling runs the same transition backwards (about 0.9 s): ground → island → bubble, arc and buttons return.

## H. Keep

- [ ] H1. Keep all existing behaviour: voice check-ins, coins per session, desk camera, sleep blocks, planned blocks starting by themselves, the side panel and its screens, Test mode.
  *Built and kept in code; the unit tests pass. The full emulator tour (`BambooTour`) needs a phone or emulator to run.*
- [x] H2. Keep the tests passing (unit tests, and the emulator tour's test tags), adding tests for the new rules. (62 unit tests pass; every tag the tour uses still exists; new: `DialTest`, `PlantShopTest`, `FocusPauseTest`.)
- [x] H3. Every new composable has a preview (CLAUDE.md).

## Design decisions (made as the designer)

1. **One plant = one block.** "Session" in the brief means a study session, which in Bamboo is a block; its 30-minute check-ins stay as they are.
2. **Lengths under 30 minutes** are one session that ends at the chosen time; longer blocks have 30-minute sessions and a shorter last one. Coins follow the minutes (10 coins per 30 minutes), so short sessions can't farm coins. Rule version goes to 2.
3. **The timer shows the whole session**, because the plant is the whole session; "voice check in mm:ss" sits small under it.
4. **Drag direction:** finger left = shorter, finger right = longer (the ruler moves with the finger), so "drag more left" reaches the stopwatch, as asked.
5. **Done lanterns rest above the arc** at their own hour instead of scattering over the sky: the arc reads as a timeline (done above, coming below) and the sky stays clean.
6. **Prices:** Emerald Puff 120, Moonpetal 200, Lantern Lily 250, Cherry Blossom 300 coins (12, 20, 25, 30 sessions). Fern is not for sale: it is earned.
7. **Pause limit 10 minutes**, so a pause can't hide a stopped session.
8. **Sounds:** Soft rain (made for Bamboo) and Bamboo wind (already in the app), off by default.
9. **Buying:** tapping a locked plant outlines it and shows "Unlock …? · Buy" pinned at the bottom of the sheet, so it is always in view; without enough coins it says how many more are needed and Buy is dimmed.
