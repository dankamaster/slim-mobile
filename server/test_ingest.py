import unittest
from ingest import connect, import_payload, link, report, validate

def row(i=1, **overrides):
    return dict(id=f"{i:064x}",case_id="JOB-001",channel="telegram",stage="notification",at_ms=1796470000000,evidence="notification",**{}) | overrides

def payload(*rows):
    return {"schema":"slim-mobile.events.v1","events":list(rows)}

class IngestTest(unittest.TestCase):
    def setUp(self): self.db=connect(":memory:")
    def tearDown(self): self.db.close()
    def test_duplicate(self):
        self.assertEqual(import_payload(self.db,payload(row())),{"added":1,"duplicate":0})
        self.assertEqual(import_payload(self.db,payload(row())),{"added":0,"duplicate":1})
    def test_collision_rollback(self):
        import_payload(self.db,payload(row()))
        with self.assertRaises(ValueError): import_payload(self.db,payload(row(2),row(at_ms=1)))
        self.assertEqual(self.db.execute("SELECT count(*) FROM events").fetchone()[0],1)
    def test_extra_field(self):
        with self.assertRaises(ValueError): validate(row(text="private"))
    def test_wrong_evidence(self):
        with self.assertRaises(ValueError): validate(row(stage="hired"))
    def test_call_requires_phone(self):
        with self.assertRaises(ValueError): validate(row(stage="call_in",evidence="call_log",duration_s=20))
        validate(row(channel="phone",stage="call_in",evidence="call_log",duration_s=20))
    def test_manual(self):
        validate(row(stage="interview_completed",evidence="manual"))
    def test_reject_bad_id(self):
        with self.assertRaises(ValueError): validate(row(id="123"))
    def test_reject_bool_timestamp(self):
        with self.assertRaises(ValueError): validate(row(at_ms=True))
    def test_report_and_link(self):
        import_payload(self.db,payload(row(),row(2,stage="interview_completed",evidence="manual")))
        link(self.db,"JOB-001","12345")
        self.assertEqual(report(self.db)["distinct_cases_by_stage"]["interview_completed"],1)
        self.assertEqual(report(self.db)["linked_cases"],1)
        with self.assertRaises(ValueError): link(self.db,"JOB-001","999")
    def test_atomic_validation(self):
        with self.assertRaises(ValueError): import_payload(self.db,payload(row(),row(2,body="private")))
        self.assertEqual(report(self.db)["distinct_cases"],0)
    def test_wrong_schema(self):
        with self.assertRaises(ValueError): import_payload(self.db,{"schema":"bad","events":[]})

if __name__=="__main__": unittest.main()
