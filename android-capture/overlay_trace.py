"""Classify marker drops before user input in the static Android QA fixture."""
import re

LEASE = re.compile(r"RING_LEASE_END overdueMs=(\d+) lastImageMs=(\d+) lastAnalysisMs=(\d+)")
LATE = re.compile(r"RING_GATE lease rem=(-?\d+) ageMs=(\d+) sampleMs=(\d+) workerMs=(\d+) uiMs=(\d+)")
START_BUDGET = 350  # PresentationLease.MINIMUM_NEW_MS.
KEEP_LIMIT = 680  # CastleCoach.MAX_AGE_MS. A fixture must not extend this on a stall.

def drops(trace):
    """A drop with fresh analysis is a real failure, even if the marker returns."""
    marker = False
    lease = None
    late = False
    states = []
    for line in trace.splitlines():
        if 'COACH_RING_DRAW ' in line:
            marker = True
            lease = None
            late = False
        elif marker and (m:=LEASE.search(line)):
            lease = tuple(map(int,m.groups()))
        elif marker and (m:=LATE.search(line)):
            remaining,age,sample,worker,ui=map(int,m.groups())
            late=(age>=KEEP_LIMIT-START_BUDGET and -820<=remaining<START_BUDGET
                  and remaining+age==KEEP_LIMIT and abs(sample+worker+ui-age)<=4)
        elif marker and 'RING_GATE ' in line:
            late=False
        elif marker and 'COACH_RING_OFF' in line:
            reason=("starved" if lease and max(lease[1:])>=KEEP_LIMIT else
                    "late-result" if late else "regression")
            states.append((reason,line))
            marker = False
            lease = None
    return states

def after_touch_removed(before,after):
    if not after.startswith(before):return False
    delta=after[len(before):]
    i=delta.find("ArenaFixture: TOUCH ")
    return i>=0 and "COACH_RING_OFF" in delta[i:]

if __name__ == "__main__":
    def check(expected,s):
        actual=[state for state,_ in drops(s)]
        assert actual==expected,(actual,expected)
    p="COACH_RING_DRAW 204,614 Caballero\n"
    o="COACH_RING_OFF\n"
    l="RING_LEASE_END overdueMs=13 lastImageMs=800 lastAnalysisMs=1021\n"
    check([],p)
    check([],o+p)
    check(["starved"],p+l+o)
    check(["starved"],p+"RING_LEASE_END overdueMs=10 lastImageMs=95 lastAnalysisMs=900\n"+o)
    check(["regression"],p+"RING_LEASE_END overdueMs=1 lastImageMs=76 lastAnalysisMs=330\n"+o)
    check(["regression"],p+o)
    check(["starved","regression"],p+l+o+p+o)
    check(["regression"],p+l+p+o)
    slow="RING_GATE lease rem=13 ageMs=667 sampleMs=287 workerMs=125 uiMs=255\n"
    check(["late-result"],p+slow+o)
    check(["regression"],p+slow+"RING_GATE no-candidate ageMs=17\n"+o)
    check(["regression"],p+"RING_GATE lease rem=580 ageMs=100 sampleMs=40 workerMs=45 uiMs=15\n"+o)
    baseline=p+o+p
    touch="ArenaFixture: TOUCH 203.0,614.0\n"
    assert not after_touch_removed(baseline,baseline+touch)
    assert not after_touch_removed(baseline,baseline+o+touch)
    assert not after_touch_removed(baseline,touch+o)
    assert after_touch_removed(baseline,baseline+touch+o)
    print("Fifteen overlay trace checks: lifecycle ordering, real stalls, and regressions")
