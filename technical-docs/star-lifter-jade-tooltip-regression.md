# Star Lifter Jade and item tooltip follow-up

- The JEI preview shortcut opens the displayed recipe only while its ID still matches the current telemetry sample. A missing, expired, or different recipe never opens a stale preview.
- The themed Jade panel keeps GTCEu rows unless it displays equivalent telemetry; in the absence of a formed snapshot it puts those compatibility rows first. GTCEu batch output can still be displayed independently of the custom telemetry packet.
- Page Up, Page Down, and the Shift-wheel shortcut intercept input only on an actual item dossier page change. At the edge, the parent screen receives the input.
- Traditional Chinese now covers the Jade overlay, item dossiers and the related part names, brand, technology names and keybinds. Existing translations were preserved. The dossier layout and rich-text controls tests cover zh_tw alongside zh_cn and en_us.

In-game follow-up: verify a recipe switch right as the preview key is pressed, connect to a server without the supplemental telemetry channel, and try Page Up/Page Down at both dossier edges in the JEI overlay.
