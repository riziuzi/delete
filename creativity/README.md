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

## Plant wireframes

[plant-wireframes/index.html](plant-wireframes/index.html): low-fidelity wireframes of the plant screens.
