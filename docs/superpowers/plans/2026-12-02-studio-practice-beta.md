# Chess Vision Studio private beta
> For agentic workers: execute as staged tests with a separate practice activity.
Goal: install Studio alongside Emerald and play the Maia-first guarded rival offline.
Architecture: existing Emerald overlay remains byte-identical; new package and screen; CI generates a private asset from pinned official weights; Android verifies its SHA before an atomic private copy.
QA: execute old rule tests, verify application ID, signature and offline manifest, install real APK on API 35 emulator, open practice, wait for automatic model validation, play with black and verify a legal first reply appears, record PNG/logcat and fail on app crashes. Use the connected private repository only and leave original branch untouched.
