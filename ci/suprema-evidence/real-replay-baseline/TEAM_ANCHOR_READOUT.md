# Real replay: candidate witness and a wider pose bank

Private, offline QA only. Same already-inspected 10 labeled frames as the baseline, not a fresh blind holdout. Extra sample poses come only from the calibration recording. No gameplay, copying of video frames into the repository, change to the Android app, or release.

| Detector | Giant localized | Balloon localized | Both simultaneously | Wrong calls among labeled types |
|---|---:|---:|---:|---:|
| Baseline, original templates | 2/10 | 3/4 | 0/4 | 0 |
| Local team-cue gate, original templates | 5/10 | 3/4 | 1/4 | 0 |
| Local team-cue gate, expanded poses | 9/10 | 3/4 | 3/4 | 2 Giant |

A separately viewed nine-frame absence check from three archived replays found one additional false Giant in a different arena. Unknown cues are not recognized troop identities; the experiment cannot pass a two-lane/hardware release gate, and no deployment recommendation was produced. In the expanded-bank experiment the same-frame cropped implementation retained every result of the whole-image implementation. Host median 33.6 ms rather than 375.1 ms; not a Redmi measurement. Six local tests passed, including 486 two-lane synthetic badge scenes, 32 crop/full numerical equivalence cases, rejection of empty or excessive evidence, and conflicting identities.

## Repeat
- Run `python -m unittest -v test_team_anchor_probe`, with NumPy, SciPy and Pillow (this run used NumPy 2.3.5/SciPy 1.17.0).
- Use the original replay baseline PNGs, plus extra local calibration frames extracted with `ffmpeg -ss 11 -i CALIBRATION -t 19 -vf 'fps=1:start_time=0,scale=360:-2' -threads 1 -start_number 11 train-%02d.png`.
- Optional negative inputs use original `-ss SECONDS ... -frames:v 1 -vf scale=360:-2`, output `neg-SOURCE-SECONDS.png`. Source 1 SHA256 `dee799ab00c83f3fd8db59a407db0430220024567d79b1e75a522fc7641dc0a3`; source 2 `9d2cf10e8e16bf5b4d75d8d78fd496d31bd79bea0714c14e1b46fd59eecfae65`; source 3 `5ec373d31a29e0807dbc5ebe1dedb00994ee2821ab7d77388017676590b99226`.
- Run `OPENBLAS_NUM_THREADS=1 python team_anchor_probe.py INPUT_DIR results.json --negatives`. Repeat with `--no-extra-poses` for the ablation.
