# Lavie-Type build profiles

- Turbo Build: pushes to lavie-type; JDK 21, ARM64-only debug APK for OnePlus 15, static preview checks, Hebrew policy tests when included and DictionaryTest. Does not replace the full suite.
- Full Build: PRs into lavie-type, pushes to lavie-integration-preview (once this workflow is synced there), and manual dispatch when available. Default four ABIs, static checks, Hebrew policy tests when included and all debug unit tests. Uploads the candidate only after tests and APK ABI verification pass. APK still needs device smoke/latency/privacy testing before release.
- Both use Gradle build cache and parallel task execution; trusted pushes can write cache, PRs read only. Native compilation cache reuse depends on actual Gradle/NDK task cacheability. No automatic cancellation of existing or future runs. No forced ref updates.
- Existing upstream Test build stays enabled for PRs to other base branches; lavie-type PRs use Full Build to avoid duplicate full tests.
- Android builds default to all ABIs unless `-PlavieTurbo=true` is explicitly set. Signing/security and optimizations unchanged.
- Manual dispatch of a new workflow may require it to exist on the default branch; no changes to main are authorized.
- Measure clean and warm build duration before claiming speedup. Verify an ARM64 APK actually installs on the device and compare with full APK.
