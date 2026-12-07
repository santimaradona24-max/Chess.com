# First held-clip transfer check on real replay frames

The test uses two archived recordings of the same arena, local only. It calibrates on six sprite crops from one recording and compares to manually labeled centers in a different recording. Both are pre-existing. No recording, UI, player data or frame has been added to the repository.

- Calibration video SHA256: `bcfc1f1bef518e207d623a7e29a577abfe7dfd67cc1b705320d227b3281263ab`.
- Evaluation video SHA256: `b75355a44f776e012f144a3db3aee59b656d9c083b6e833ad02e46ee91ef5c48`.
- Inputs are PNG extracted with `ffmpeg -ss SECONDS -i VIDEO -frames:v 1 -vf scale=360:-2`.
- 10 visually annotated frames, 2 classes, one route/arena, threshold 0.735/0.75 and 14 px center tolerance. Review before extrapolating: annotation anchors are manual and approximate. Only Giant and Balloon are scored; other troops are not inferred.
- Giant: 2/10 correct. Balloon: 3/4 correctly localized, 0/6 detections absent. Both simultaneously: 0/4. Darkness, poses and overlap remain problems; not suitable to commit to a real-time defense choice. No changes to app or distribution.

The threshold and label set are captured with the script. Any tuning after inspecting these results makes this recording an analysis set, not a new blind holdout. No performance claim for other arenas, lanes, cards, variants or users.
