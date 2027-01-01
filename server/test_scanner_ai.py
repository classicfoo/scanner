import io,json,os,tempfile,time,unittest,threading
from pathlib import Path
from PIL import Image
import scanner_ai as a
class ScannerTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        a.DATA=Path(self.temp.name)
        a.JOBS.clear();a.RATE.clear();a.TEXT_RATE.clear()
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
    def test_title(self):
        def event(title):
            return json.dumps({'type':'item.completed','item':{'type':'agent_message','text':json.dumps({'image':'not trusted','title':title})}})
        self.assertEqual(a.title_from_events(event('Utility Bill')), 'Utility Bill')
        self.assertEqual(a.title_from_events(event('../../private')), '')
        self.assertEqual(a.title_from_events('not json'), '')
        self.assertEqual(a.title_from_events(event('a'*81)), '')
        self.assertEqual(a.title_from_events(event('交通文件')), '交通文件')
    def test_text(self):
        sample={'lines':[{'text':'Example document','x':.1,'y':.1,'w':.8,'h':.03}]}
        def event(value):
            return json.dumps({'type':'item.completed','item':{'type':'agent_message','text':json.dumps(value)}})
        self.assertEqual(json.loads(a.text_from_events(event(sample))),sample)
        for bad in [{'lines':[]},{'lines':[{'text':'bad','x':-1,'y':.1,'w':.8,'h':.1}]}]:
            with self.assertRaises(ValueError):a.text_from_events(event(bad))
        old=a.transcribe;a.transcribe=lambda raw,jid:a.text_from_events(event(sample))
        try:
            jid=a.start('owner',b'example','text')
            for _ in range(100):
                if a.JOBS[jid]['status']!='processing':break
                time.sleep(.01)
            self.assertEqual(a.JOBS[jid]['status'],'ready')
            self.assertEqual(json.loads(a.JOBS[jid]['result']),sample)
            self.assertEqual(len(a.RATE),0);self.assertEqual(len(a.TEXT_RATE),1)
            self.assertEqual(a.start('owner',b'example','text'),jid)
        finally:a.transcribe=old
    def test_job(self):
        old=a.render;a.render=lambda raw,jid:(b'fake-result','Utility Bill')
        try:
            jid=a.start('owner',b'sample');self.assertIsNotNone(jid)
            for _ in range(100):
                if a.JOBS[jid]['status']!='processing':break
                time.sleep(.01)
            self.assertEqual(a.JOBS[jid]['status'],'ready')
            self.assertEqual(a.JOBS[jid]['result'],b'fake-result');self.assertEqual(a.JOBS[jid]['title'],'Utility Bill')
            self.assertEqual(a.start('owner',b'sample'),jid)
            self.assertEqual(len(a.RATE),1)
            self.assertFalse(a.cancel_job('other',jid))
            self.assertTrue(a.cancel_job('owner',jid))
            self.assertEqual(a.JOBS[jid]['status'],'cancelled')
            self.assertIsNone(a.JOBS[jid]['result'])
            with a.LOCK:
                a.JOBS[jid]['expires']=0;a.cleanup_locked()
            self.assertNotIn(jid,a.JOBS)
        finally:a.render=old
    def test_cancel_active(self):
        old=a.render;started=threading.Event();release=threading.Event()
        def fake(raw,jid):
            started.set();release.wait(2);return b'late-result','Private title'
        a.render=fake
        try:
            jid=a.start('owner',b'active');self.assertTrue(started.wait(1))
            self.assertEqual(a.start('owner',b'active'),jid)
            self.assertTrue(a.cancel_job('owner',jid))
            self.assertEqual(a.JOBS[jid]['status'],'cancelling')
            self.assertIsNone(a.start('owner',b'another'))
            release.set()
            for _ in range(100):
                if a.JOBS[jid]['status']=='cancelled':break
                time.sleep(.01)
            self.assertEqual(a.JOBS[jid]['status'],'cancelled')
            self.assertIsNone(a.JOBS[jid]['result'])
        finally:release.set();a.render=old
if __name__=='__main__':unittest.main()
