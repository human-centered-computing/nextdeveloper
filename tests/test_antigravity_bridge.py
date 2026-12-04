import importlib.util,sys,unittest,json
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import cli_bridge as b
class Tests(unittest.TestCase):
 def test_prefers_installed_subscription_binary(self):
  with patch.object(b.shutil,'which',side_effect=lambda name:'/installed/agy' if name=='agy' else None):self.assertEqual(b.google_cli_binary(),'/installed/agy')
 def test_session_only_deny_rules(self):
  cmd=b.antigravity_command('/installed/agy','untrusted prompt',90)
  self.assertEqual(cmd[cmd.index('--mode')+1],'plan');self.assertNotIn('--dangerously-skip-permissions',cmd)
  settings=json.loads(cmd[cmd.index('--settings')+1]);self.assertIn('command(*)',settings['permissions']['deny']);self.assertIn('read_file(*)',settings['permissions']['deny']);self.assertIn('mcp(*)',settings['permissions']['deny'])
 def test_generation_parses_response_and_keeps_provider_alias(self):
  def run(cmd,**kw):return type('Result',(),{'returncode':0,'stdout':json.dumps({'status':'SUCCESS','response':'Synthetic reply'}),'stderr':''})()
  with patch.object(b,'probe_providers',return_value={'gemini-cli':{'installed':True,'authenticated':True,'version':'1.5.23'}}),patch.object(b,'google_cli_binary',return_value='/installed/agy'),patch.object(b.subprocess,'run',side_effect=run):
   result=b.execute_cli('gemini-cli','hello','ANALYST',90);self.assertEqual(result['output'],'Synthetic reply');self.assertEqual(result['modelVersion'],'antigravity-cli-1.5.23')
 def test_non_success_envelope_fails_closed(self):
  with patch.object(b,'probe_providers',return_value={'gemini-cli':{'installed':True,'authenticated':True,'version':'1.5.23'}}),patch.object(b,'google_cli_binary',return_value='/installed/agy'),patch.object(b.subprocess,'run',return_value=type('Result',(),{'returncode':0,'stdout':'{"status":"WAITING","response":""}','stderr':''})()):
   with self.assertRaises(RuntimeError):b.execute_cli('gemini-cli','hello','ANALYST',90)
if __name__ == "__main__":
 unittest.main()
