# Lavie-Type: development handoff and acceptance criteria

Work only on the lavie-type branch. Keep upstream main unchanged. This is a personal Android IME based on HeliBoard (GPL-3.0); retain licenses and notices. Never claim a feature or APK is tested until verified.

## Device and ergonomics
Target OnePlus 15: official display 6.78 in, 1272 x 2772 px, 20:9, adaptive 1–120 Hz (165 Hz in supported games). Source: https://www.oneplus.com/us/15/specs
Use actual configuration/dp, window insets and adjustable sizing, not hard-coded physical pixel dimensions. User is left-handed and primarily uses portrait. Current experimental portrait defaults: height 108%, bottom row 112%, bottom padding 125%, gaps 85% of original; validate on-device with both gesture and three-button navigation, large fonts, landscape and one-handed mode. Preserve room for conversation. Keep touch targets distinct from visual boundaries.

## Interaction
- Short immediate key haptics, quiet sound, accent-tinted pressed state; retain DND and user controls. Compare 12 ms raw pulse with native keyboard tap on actual hardware.
- Add transient localized halo with bounded invalidation, no allocations in hot draw loop; respect reduced motion. Existing accent press tint is not yet an animated halo.
- Hebrew-specific bottom-left delete key, inward drag for word/selection deletion, reversible before release, accidental swipe protection. Existing delete swipe threshold fix is committed; repositioning and direction-specific UX are outstanding.
- Spacebar cursor movement, long press, rapid repeat, undo. Test RTL/LTR, selections, emoji graphemes and composing text.

## Language intelligence
- Starter wordlist: lavie-assets/hebrew-starter.combined (324 unique words and 71 bigrams). Import and validate actual parser first; not a comprehensive language model.
- Research permissively licensed Hebrew dictionary/corpus and existing native proximity correction. Add contextual Hebrew candidate ranking, keyboard adjacency and final-letter corrections (כ/ך, מ/ם, נ/ן, פ/ף, צ/ץ), personal local learning, explicit rejection of incorrect corrections, and measured typo benchmarks. Do not replace valid rare words recklessly.
- Local-first, asynchronous model inference if beneficial; never block key input. Evaluate lightweight statistical baseline before neural model. No automatic external submission of text or clipboard, no passwords/secure fields, no background screen capture.

## Tools and privacy
- ChatGPT and Translate toolbar shortcuts exist; actual in-field translation, user-approved screen sharing and AI suggestions remain incomplete.
- Keep clipboard manual deletion and pinning; no automatic expiry by default, skip sensitive marked clips, locked/incognito sessions. Test unmarked secrets and backup behavior; consider storage quota and clear-all including pinned with confirmation.
- Emoji artwork only under compatible license; avoid copying proprietary Apple assets.

## Build and verification
- GitHub Actions workflow .github/workflows/build-debug-apk.yml supports manual dispatch and push to lavie-type, but no runs have been observed. Fork may require Actions enablement by owner.
- Verify compile SDK/NDK/Gradle compatibility, build debug APK, run unit tests, lint and device smoke tests. Verify preview installs separately and no authority conflict. Report exact commit and run/artifact links. Do not merge main or weaken security to fix build.
- Keep user informed of real progress and blockers. Do not report percentages unsupported by acceptance tests.
