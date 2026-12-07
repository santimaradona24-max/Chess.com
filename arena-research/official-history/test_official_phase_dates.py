from datetime import date
import csv,os
import unittest
from audit_official_phase_dates import phase
class PatchDateTests(unittest.TestCase):
    def test_article_and_section_are_distinct(self):
        self.assertEqual(phase("Balance Update – August 26th","August Balance Changes",date(2026,8,4)),
            ("explicit-balance-update",date(2026,8,26),"year-resolved-near-publication"))
    def test_year_crossing(self):
        self.assertEqual(phase("January 2nd","Balance notes",date(2025,12,31))[1],date(2026,1,2))
        self.assertEqual(phase("Maintenance: December 29th 2026","Update",date(2027,1,7))[1],date(2026,12,29))
    def test_ambiguous_and_non_balance_hold(self):
        self.assertIsNone(phase("February 3rd","February events",date(2025,2,3)))
        self.assertIsNone(phase("March 7 - April 2","Balance Changes",date(2026,3,7)))
        self.assertIsNone(phase("February 31st","Balance Changes",date(2026,2,10)))
        self.assertIsNone(phase("January 2nd","Balance Changes",date(2026,5,1)))
        self.assertIsNone(phase("Balance Update – December 29th 2026","Balance Changes",date(2025,12,29)))
    def test_actual_august_and_september_phases(self):
        p=os.environ.get('ARENA_PHASE_AUDIT')
        if not p:self.skipTest('optional archive input')
        with open(p) as f:rows=list(csv.DictReader(f,delimiter='\t'))
        for slug,expected in [('final-august-balance-changes-826',{('2026-08-04','2026-08-04'),('2026-08-26','2026-08-04')}),
                              ('september-balance-changes-2027',{('2026-09-16','2026-09-23'),('2026-09-08','2026-09-23')})]:
            self.assertTrue(expected.issubset({(x['section_date'],x['published_date']) for x in rows if x['official_url'].endswith('/'+slug+'/')}))
if __name__=='__main__':unittest.main()
