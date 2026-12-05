import importlib.util,json,subprocess,tempfile,unittest
from pathlib import Path
SPEC=importlib.util.spec_from_file_location('exporter',Path(__file__).resolve().parents[1]/'scripts/export-module-docs.py');module=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(module)
class DocumentationExportTests(unittest.TestCase):
 def test_only_committed_allowlisted_docs_with_revision_links_and_explicit_missing_api(self):
  with tempfile.TemporaryDirectory() as temp:
   root=Path(temp);repo=root/'nextai';repo.mkdir();subprocess.run(['git','init',str(repo)],check=True,capture_output=True)
   (repo/'README.md').write_text('# AI guide\nCommitted guide')
   (repo/'.runtime').mkdir();(repo/'.runtime/secret.md').write_text('synthetic runtime secret')
   (repo/'.env').write_text('TOKEN=synthetic-secret')
   subprocess.run(['git','-C',str(repo),'add','README.md'],check=True)
   subprocess.run(['git','-C',str(repo),'-c','user.name=Test','-c','user.email=test@example.invalid','commit','-m','source'],check=True,capture_output=True)
   revision=subprocess.check_output(['git','-C',str(repo),'rev-parse','HEAD'],text=True).strip()
   (repo/'README.md').write_text('uncommitted content must not appear')
   config=root/'nextconfig/harran.edu.tr/NextLife';config.mkdir(parents=True);(config/'module-catalog.json').write_text(json.dumps({'modules':[{'module':'NextAI','status':'pilot'},{'module':'NextMissing','status':'planned'}]}))
   output=root/'out';module.export(root,output)
   data=json.loads((output/'nextai.json').read_text());self.assertEqual(data['sourceRevision'],revision);self.assertEqual(data['documents'][0]['content'],'# AI guide\nCommitted guide');self.assertIn('/blob/'+revision+'/',data['documents'][0]['sourceUrl']);self.assertNotIn('secret',json.dumps(data));index=json.loads((output/'index.json').read_text());self.assertFalse(index['modules'][1]['apiPublished']);self.assertEqual(json.loads((output/'nextmissing.json').read_text())['documents'],[])
 def test_catalog_cannot_escape_output_directory(self):
  with tempfile.TemporaryDirectory() as temp:
   root=Path(temp);config=root/'nextconfig/harran.edu.tr/NextLife';config.mkdir(parents=True);(config/'module-catalog.json').write_text(json.dumps({'modules':[{'module':'Next../escape','status':'planned'}]}))
   with self.assertRaises(AssertionError):module.export(root,root/'out')
