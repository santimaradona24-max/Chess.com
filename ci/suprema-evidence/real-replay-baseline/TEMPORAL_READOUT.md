# Candidate persistence is not enough to identify a troop

Offline ablation on the same ten previously inspected timestamps, scoring only the final sample of each window. At each timestamp t, extract t−0.75, t−0.50, t−0.25 and t from the evaluation clip with the same single-frame FFmpeg command used for the baseline. These are 40 inference inputs but only 10 labeled scoring times. Intermediate frames are not labeled and do not get credit as correct. Same expanded reference bank as the candidate experiment.

| Consecutive observations | Giant hit / 10 | Balloon hit / 4 | Joint hit / 4 | False known identities |
|---|---:|---:|---:|---:|
| 1 | 9 | 3 | 3 | 2 |
| 2 | 9 | 3 | 3 | 2 |
| 3 | 6 | 3 | 1 | 1 |
| 4 | 6 | 3 | 1 | 0 |

Four repeats eliminate both observed false positives but discard two of three correctly recognized simultaneous threats and need at least 750 ms of consecutive evidence after acquisition at this sampling cadence. Even two repeats leave both known false positives intact. Do not ship this as a fix. A stable false identity is still false. Six of ten Giant labels survive the strictest test, not proof that the detection is safe on new clips or for other cards. Next experiment should improve the independent identity evidence (positive and near-confuser poses), and keep temporal persistence for continuity only. No advice or Android integration is exercised.

`python -m unittest -q test_temporal_witness`: five tests, including 123 two-card cases, rejects ties, missed observations, abrupt motion, and identity changes.
