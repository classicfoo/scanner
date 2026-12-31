import io,json,os,tempfile,time,unittest
from pathlib import Path
from PIL import Image
import scanner_ai as a
class ScannerTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        a.DATA=Path(self.temp.name)
        a.JOBS.clear();a.RATE.clear()
    def tearDown(self):self.temp.cleanup()
    def test_pair_and_auth(self):
        code=a.new_pair()['code'];self.assertIsNone(a.pair('0'*32))
        token=a.pair(code);self.assertIsNotNone(token);self.assertIsNone(a.pair(code))
        self.assertEqual(a.owner('Bearer '+token),a.digest(token))
        self.assertIsNone(a.owner('Bearer '+'0'*64))
        second=a.pair(a.new_pair()['code']);self.assertIsNotNone(second);self.assertIsNone(a.owner('Bearer '+token))
    def test_normalize(self):
        out=io.BytesIO();Image.new('RGB',(200,300),'white').save(out,'JPEG')
        self.assertEqual(Image.open(io.BytesIO(a.normalize(out.getvalue()))).size,(200,300))
        with self.assertRaises(Exception):a.normalize(b'invalid')
    def test_events(self):
        tid='01a2ce6d-cc40-7953-ae03-3c3705f79033'
        stream='\n'.join(json.dumps(x) for x in [{'type':'thread.started','thread_id':tid},{'type':'item.completed','item':{'tool':'image_generation'}},{'type':'turn.completed'}])
        self.assertEqual(a.events(stream),(tid,True,True))
        self.assertEqual(a.events('garbage'),(None,False,False))
    def test_job(self):
        old=a.render;a.render=lambda raw:b'fake-result'
        try:
            jid=a.start('owner',b'sample');self.assertIsNotNone(jid)
            for _ in range(100):
                if a.JOBS[jid]['status']!='processing':break
                time.sleep(.01)
            self.assertEqual(a.JOBS[jid]['status'],'ready')
            self.assertEqual(a.JOBS[jid]['result'],b'fake-result')
            with a.LOCK:
                a.JOBS[jid]['expires']=0;a.cleanup_locked()
            self.assertNotIn(jid,a.JOBS)
        finally:a.render=old
if __name__=='__main__':unittest.main()
