"""Check real logcat evidence after the instrumented Android scenario."""
import pathlib
import sys


def validate(path):
    drawn, proofs = False, 0
    for line in path.read_text(errors="replace").splitlines():
        if ": COACH_RING_ON " in line or ": COACH_RING_OFF" in line:
            drawn = False
        if ": COACH_RING_DRAW " in line:
            drawn = True
        if ": GUIDANCE " in line:
            if not drawn:
                raise AssertionError(f"{path}: actionable advice preceded its first canvas draw")
            proofs += 1
    if not proofs:
        raise AssertionError(f"{path}: no actionable advice exercised")
    print(f"{path}: {proofs} actionable presentation(s) backed by actual canvas draw")


for source in sys.argv[1:]:
    validate(pathlib.Path(source))
