# Star Lifter terminal UI follow-up

- Supply confirmation uses the quote rendered beside its button, pinned when the player presses the button. If that quote changes before release or submission, the terminal reports the new quote without paying. The server checks both the quote signature and the current authoritative cost against the last synchronized quote.
- GT title controls, side tabs and configuration controls remain non-interactive during the clipped startup reveal. Existing disabled controls stay disabled; the normal, reduced-motion, and minimal paths restore the applicable input promptly.
- The server uses the same permission calculation for the terminal status and work/visual control requests. Visitors to a claimed machine see a disabled action and a read-only hint. Unclaimed machines retain their existing behavior.
- Traditional Chinese covers the terminal strings, including the new hint, without replacing old translations. The existing packet layout and main protocol number are unchanged.

In-game checks still to perform: reload a changed supply quote mid-click, compare owner and visitor controls, and click the stock side tabs while the boot animation is hiding them.

Verification: isolated Gradle compilation, JAR reobfuscation and 13 targeted JUnit tests passed. The three language files contain the same 811 terminal keys; the Traditional Chinese placeholders match the source.
