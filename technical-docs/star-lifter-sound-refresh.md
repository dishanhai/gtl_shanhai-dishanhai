# Star Lifter sound refresh

- Replaced ignition, rotation, close pass, stellar resonance, collector bed, fault and shutdown. The three continuous beds crossfade their seam. World samples remain mono for Minecraft's positional audio and use the existing distance, pitch and volume rules.
- The original terminal boot event still uses a 5.6-second clip and its existing skip/stop path. Ten terminal actions now use the separate, dry digital cues.
- Fullscreen research gets distinct node focus/selection/lock, prerequisite route, map zoom/centering, request, calculation, unlock, certification, breakthrough and legacy cues. Hover and zoom feedback are rate limited. Calculation starts only after a request has actually waited 280 ms, and stops on acknowledgement or when leaving the page; leaving does not cancel server work. Ordinary and rare success cues follow observed progression; the response only supplies failure feedback or confirmation for commands without a progression cue.
- Research uses the existing research volume slider; engineering retains its separate volume slider. Sounds are client-side. No packet contents, research rules, world-save format or gameplay timing changed.

## Client acceptance

1. In a formed installation, verify rotation and stellar loops while following a ring, then approach, listen for one near pass, and shut down. Compare front/rear and near/far with headphones.
2. Open the terminal in full boot mode, let it finish, and reopen it and skip early. Check that the boot sound stops and that navigation and settings have short distinct transients.
3. Open the fullscreen research view. Check mouse and keyboard, locked nodes, prerequisites, scrolling zoom and return. Try a fast and a delayed research acknowledgement, server rejection, leaving while waiting and replaying a ceremony. A fast reply should not start the calculation bed; a delayed reply should end it; a successful node should play one unlock cue.
4. Check research volume zero, reduced motion, all three supported subtitle languages, and close/disconnect while a long cue is playing.
