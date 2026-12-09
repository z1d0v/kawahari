# Phase 0.1 — 15-Minute Bike Reality Check

Before finalizing HUD chrome layout or implementing Phase 4 bike telemetry, capture these 5 ground-truth facts on the 2024 Ninja H2 SX SE using the existing SpinBridge direct-mode build:

1. **864×320 Chrome Check (1 photo):**
   - Take one photo of the TFT while SpinBridge direct mode is displayed.
   - Confirm whether the bike's own **top header** (gear, riding mode, speed, KEBC/KQS) and **bottom footer** (6-bar fuel, ambient temp, clock) stay visible outside the `864×320` frame.
   - Outcome sets default `DashChromeMode`: `VIEWPORT_NO_CHROME` vs `FULL_864x320`.
2. **Physical Shift-Up LEDs:**
   - Confirm whether the physical shift LEDs above the TFT remain active while in SPIN direct mode.
3. **Handlebar Key Mapping & Long-Press Behavior:**
   - Log exact `(keyCode, action)` events for short press and long hold on:
     - Upper MODE
     - Lower MODE
     - Middle (OK)
     - RESET (Back)
     - Fn
   - Verify whether `Middle` reaches the app once SPIN mirroring is open, and whether `PRESS` arrives before long-press is consumed by the bike.
4. **Direct-Mode FPS & Key Latency Baseline:**
   - Record direct-mode `FramebufferUpdateRequest` cadence (Hz) and phone-side `keyRx → jpegReady → tcpWriteDone → nextRequestRx` timestamps.
5. **Read-Only Telemetry & Units (`0x300` + `0x000C0000` + `0x00010000`):**
   - Confirm neutral gear raw integer value (`i22`), 6-bar fuel encoding, consumption units, and whether any ambient-light / day-night flag is exposed.
   - Strip VIN and Bluetooth MAC before saving sanitized notes in `docs/protocol/`.
