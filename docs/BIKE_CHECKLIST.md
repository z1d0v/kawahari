# H2 SX SE First-Connect Bike Checklist

A quick, read-only field verification checklist for validating Kawahari on a physical **2024 Kawasaki Ninja H2 SX SE** TFT dash.

1. **`864×320` TFT Chrome Mode (1 photo):**
   - Connect Kawahari and take one photo of the TFT while mirroring is active.
   - Confirm whether the bike's native **top header** (gear, riding mode, speed, KEBC/KQS) and **bottom footer** (6-bar fuel, ambient temp, clock) remain visible outside the `864×320` frame.
   - Use this to pick the default `DashChromeMode`: `VIEWPORT_NO_CHROME` vs `FULL_864x320`.
2. **Physical Shift-Up LEDs:**
   - Confirm whether the physical shift LEDs above the TFT remain active while mirroring is displayed.
3. **Handlebar Switchgear Mapping & Long-Press Behavior:**
   - Verify exact `(keyCode, action)` events for short press and long hold on:
     - Upper `MODE`
     - Lower `MODE`
     - Middle (`OK`)
     - `RESET` (Back)
     - `Fn`
   - Confirm `Middle` reaches Kawahari while mirroring is active and verify short-press vs long-press timing.
4. **Frame Cadence & Key Latency Baseline:**
   - Record `FramebufferUpdateRequest` cadence (Hz) and phone-side `keyRx → jpegReady → tcpWriteDone → nextRequestRx` latency under locked-screen operation.
5. **Read-Only Telemetry & Units (`0x300` + `0x000C0000` + `0x00010000`):**
   - Confirm neutral gear raw integer value, 6-bar fuel encoding, consumption units, and whether an ambient-light / day-night flag is exposed.
   - Never commit raw captures containing VINs or Bluetooth MAC addresses.
