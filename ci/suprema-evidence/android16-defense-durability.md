# Android 16: defense marker durability

Test scope: recorded threat/invalid-state transitions in the Android 16 emulator. This is not a live Clash Royale match, coverage of other cards/arenas, or validation on Redmi/HyperOS hardware.

| Cycle | Before: reaction (ms) | Before: visible (ms) | After: reaction (ms) | After: uninterrupted (ms) |
|---|---:|---:|---:|---:|
| 1 | 622 | 660 | 478 | 3610 |
| 2 | 668 | 671 | 681 | 3201 |
| 3 | 560 | 669 | 582 | 3646 |

All fixed-build cycles displayed the expected Murciélagos marker and cleared after the fixture changed to an incompatible state. Composite screenshots were inspected. The renderer uses thinner split arcs for this case; it does not change the analysis thresholds or frame expiry.

- Baseline run: 47872310012; artifact: 16083546593.
- Fixed build: 8f552749dc6a61feeebab3371ffb8d919ed671e5; run: 47876271129; API 36 artifact: 16085816533, SHA256 `7b6ce4411ebfd0bff7fa72fd4df32cda24ff3fe4aa7da0d773ceb361fec92961`.
- Release gates not implied: physical Redmi 14C / HyperOS 3 on Android 16, room for different cards and trace variety, and separate update/distribution approval. No stable channel changes.
