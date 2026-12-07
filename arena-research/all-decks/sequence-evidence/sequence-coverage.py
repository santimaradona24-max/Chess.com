"""Count requested raw scopes without presenting unrun inputs as combat evidence."""
from collections import Counter
import csv,json,sys
with open(sys.argv[1]) as f:
    families=Counter(r['key'] for r in csv.DictReader(f,delimiter='\t'))
n=sum(families.values())
assert n>0 and len(families)>2
pair=sum(a*b for x,a in families.items() for y,b in families.items() if x!=y)
triple=sum(a*b*(n-a-b) for x,a in families.items() for y,b in families.items() if x!=y)
# Asymmetric (own immediate response form vs enemy order). Opponent may not
# have two forms from the same family in this counting model. Some of the
# enumerated inputs fail hand/availability, modes, elixir or placement.
meta={'catalog_forms':n,'same_deck_families':len(families),
      'opponent_ordered_pair_raw':pair,'opponent_ordered_triple_raw':triple,
      'pairs_times_one_own_form_times_3_gaps_times_2_lanes_raw':pair*n*3*2,
      'triples_times_one_own_form_times_3_gaps_times_2_lanes_raw':triple*n*3*2,
      'triples_times_one_own_form_times_3_gaps_times_2_lanes_times_576_centers_raw':triple*n*3*2*576}
print(json.dumps(meta,indent=2))
