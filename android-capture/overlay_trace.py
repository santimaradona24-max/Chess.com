"""Classify marker drops before user input in the static Android QA fixture."""
import re

LEASE = re.compile(r"RING_LEASE_END overdueMs=(\d+) lastImageMs=(\d+) lastAnalysisMs=(\d+)")
KEEP_LIMIT = 680  # CastleCoach.MAX_AGE_MS. A fixture must not extend this on a stall.

def drops(trace):
    """A drop with fresh analysis is a real failure, even if the marker returns."""
    marker = False
    lease = None
    states = []
    for line in trace.splitlines():
        if 'COACH_RING_DRAW ' in line:
            marker = True
            lease = None
        elif marker and (m:=LEASE.search(line)):
            lease = tuple(map(int,m.groups()))
        elif marker and 'COACH_RING_OFF' in line:
            states.append(("starved" if lease and max(lease[1:])>=KEEP_LIMIT else "regression",line))
            marker = False
            lease = None
    return states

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
    print("Eight overlay trace checks including fresh-frame failures and real stalls")
