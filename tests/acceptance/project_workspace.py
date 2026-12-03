#!/usr/bin/env python3
"""Explicit isolated local acceptance stack. No institution container, volume or repository is modified.
Uses cached runtime/runner/Postgres images, new jars, signed fixture OIDC and real NextProject/Git/test execution.
--live-local-ai proxies only synthetic developer generation to the existing approved local-llm route.
"""
from __future__ import annotations
import argparse,base64,http.server,json,os,secrets,socket,subprocess,sys,tempfile,threading,time,urllib.parse,urllib.request,urllib.error,uuid
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'scripts'))
import delivery_bridge,github_bridge


def command(*args,input=None,check=True,timeout=180):
 p=subprocess.run(args,input=input,text=True,capture_output=True,timeout=timeout)
 if check and p.returncode:raise RuntimeError('Command failed: '+args[0]+' '+p.stderr[-600:])
 return p.stdout.strip()

def request(url,body=None,token=None,headers=None,timeout=30):
 data=json.dumps(body).encode() if body is not None else None
 h={'Content-Type':'application/json',**(headers or {})}
 if token:h['Authorization']='Bearer '+token
 req=urllib.request.Request(url,data=data,headers=h)
 with urllib.request.urlopen(req,timeout=timeout) as response:
  raw=response.read();return json.loads(raw) if raw else {}

def freeport():
 with socket.socket() as s:s.bind(('127.0.0.1',0));return s.getsockname()[1]

def main():
 parser=argparse.ArgumentParser();parser.add_argument('--nextproject-jar',required=True);parser.add_argument('--serve',action='store_true');parser.add_argument('--live-local-ai',action='store_true');args=parser.parse_args()
 prefix='nd-check-'+uuid.uuid4().hex[:8];resources=[];images=[];networks=[]
 api_port,np_port,ui_port=freeport(),freeport(),freeport();institution=str(uuid.uuid4());stop=threading.Event()
 api='http://127.0.0.1:'+str(api_port);np='http://127.0.0.1:'+str(np_port);base='http://127.0.0.1:'+str(ui_port)
 counts={'evaluations':0,'liveGenerations':0};authcodes={};live_credentials=None
 with tempfile.TemporaryDirectory(prefix='nd-workspace-acceptance-') as tmp:
  temp=Path(tmp);source=temp/'product';source.mkdir();remote=temp/'product.git'
  command('git','init','-q','-b','main',str(source));command('git','-C',str(source),'config','user.name','Acceptance');command('git','-C',str(source),'config','user.email','acceptance@example.invalid')
  (source/'README.md').write_text('Existing repository remains intact.\n');(source/'sibling.bin').write_bytes(b'\0'*2048)
  command('git','-C',str(source),'add','.');command('git','-C',str(source),'commit','-qm','Actual source baseline')
  command('git','clone','--bare',str(source),str(remote));sha=command('git','-C',str(source),'rev-parse','HEAD')
  github_bridge._ssh_url=lambda repo:str(remote) if repo=='human-centered-computing/fixture-product' else (_ for _ in ()).throw(ValueError('Fixture repository only'))
  identities=temp/'identities.json'
  signer="""const c=require('node:crypto'),f=require('node:fs');const {publicKey,privateKey}=c.generateKeyPairSync('rsa',{modulusLength:2048});const key=publicKey.export({format:'jwk'});key.kid='acceptance';key.alg='RS256';key.use='sig';let out={jwks:{keys:[key]},tokens:{}};for(const name of ['operator','reviewer','viewer']){let now=Math.floor(Date.now()/1000);let body={iss:process.argv[1]+'/id/realms/test',sub:name,preferred_username:name,name:name,aud:['nextdeveloper-api','nextproject-api'],azp:'nextdeveloper-web',iat:now,exp:now+7200,institution_id:process.argv[2],realm_access:{roles:name==='viewer'?['nextdeveloper.view','nextproject.view']:['NEXTDEVELOPER_ADMIN','nextdeveloper.view','nextproject.view','nextproject.create','nextproject.update']}};let b=Buffer.from(JSON.stringify({alg:'RS256',kid:'acceptance'})).toString('base64url')+'.'+Buffer.from(JSON.stringify(body)).toString('base64url');out.tokens[name]=b+'.'+c.sign('RSA-SHA256',Buffer.from(b),privateKey).toString('base64url');}f.writeFileSync(process.argv[3],JSON.stringify(out),{mode:0o600});"""
  command('node','-e',signer,base,institution,str(identities));identity=json.loads(identities.read_text());tokens=identity['tokens']
  fixture_token=temp/'nextai-token';fixture_token.write_text('acceptance-nextai');fixture_token.chmod(0o644)
  if args.live_local_ai:
   container=json.loads(command('docker','inspect','hcc-nextdeveloper-api-1'))[0]
   env=dict(x.split('=',1) for x in container['Config']['Env'] if '=' in x)
   live_credentials={k:env[k] for k in ['NEXTAI_CLIENT_ID','NEXTAI_CLIENT_SECRET','NEXTAI_TOKEN_URI']}
  live_token={'value':None,'expires':0}
  def live_generate(payload):
   if not live_token['value'] or time.time()>live_token['expires']:
    url=live_credentials['NEXTAI_TOKEN_URI'].replace('http://hcc-nextid:8080','http://127.0.0.1:8180')
    data=urllib.parse.urlencode({'grant_type':'client_credentials','client_id':live_credentials['NEXTAI_CLIENT_ID'],'client_secret':live_credentials['NEXTAI_CLIENT_SECRET']}).encode()
    with urllib.request.urlopen(urllib.request.Request(url,data=data),timeout=15) as response:result=json.load(response)
    live_token.update(value=result['access_token'],expires=time.time()+result['expires_in']-30)
   counts['liveGenerations']+=1
   return request('http://127.0.0.1:8205/api/nextai/gateway/v1/providers/local-llm/generate',payload,live_token['value'],timeout=360)
  class Handler(http.server.BaseHTTPRequestHandler):
   def log_message(self,*args):pass
   def send(self,status,body):
    raw=json.dumps(body).encode();self.send_response(status);self.send_header('Content-Type','application/json');self.send_header('Cache-Control','no-store');self.end_headers();self.wfile.write(raw)
   def do_GET(self):
    path=urllib.parse.urlparse(self.path).path
    if path=='/id/realms/test/protocol/openid-connect/certs':return self.send(200,identity['jwks'])
    if path=='/id/realms/test/protocol/openid-connect/auth':
     q=urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query);code=uuid.uuid4().hex;authcodes[code]={'challenge':q.get('code_challenge',[''])[0],'user':'operator'}
     redirect=q['redirect_uri'][0]
     if not redirect.startswith(base+'/'):return self.send(400,{})
     self.send_response(302);self.send_header('Location',redirect+'?'+urllib.parse.urlencode({'code':code,'state':q['state'][0]}));self.end_headers();return
    if path=='/test/summary':return self.send(200,{**counts,**summary})
    if path=='/test/stop':stop.set();return self.send(200,{'stopping':True})
    if path=='/nh/api/v1/status':return self.send(200,{'policyVersion':'fixture-status','mode':'STATUS_ONLY','modelVersion':'none'})
    if path=='/api/nextai/gateway/v1/providers':return self.send(200,[{'id':'fixture-producer','name':'Acceptance route','modelId':'fixture-or-live-local-model','connectionId':'fixture','local':True,'enabled':True},{'id':'disabled-route','name':'Unavailable route','modelId':'none','connectionId':'none','local':True,'enabled':False}])
    if path=='/v1/github/workspaces':return self.send(200,{'roleWorkspaces':github_bridge.CANONICAL_ROLE_WORKSPACES,'platformRepositories':[]})
    if path=='/health':return self.send(200,{'providers':{},'github':{'status':'READY','totalCanonicalRoles':12}})
    if path.startswith('/api/'):
     return self.proxy('GET',api+self.path,None)
    if path=='/assets/runtime-config.json':return self.send(200,{'appName':'NextDeveloper acceptance','auth':{'enabled':True,'url':base+'/id','realm':'test','clientId':'nextdeveloper-web'},'portalHomeUrl':'','production':False})
    target=ROOT/'ui/public'/('index.html' if path in ('/','/auth/callback') else path.lstrip('/'))
    if not target.resolve().is_relative_to((ROOT/'ui/public').resolve()) or not target.is_file():return self.send(404,{})
    import mimetypes
    self.send_response(200);self.send_header('Content-Type',mimetypes.guess_type(str(target))[0] or 'application/octet-stream');self.end_headers();self.wfile.write(target.read_bytes())
   def proxy(self,method,url,data):
    headers={k:v for k,v in self.headers.items() if k.lower() in ('authorization','content-type','idempotency-key','x-nd-actor-id','x-nd-actor-token')}
    try:
     req=urllib.request.Request(url,data=data,headers=headers,method=method)
     with urllib.request.urlopen(req,timeout=30) as response:raw=response.read();status=response.status
    except urllib.error.HTTPError as error:status=error.code;raw=error.read()
    self.send_response(status);self.send_header('Content-Type','application/json');self.end_headers();self.wfile.write(raw)
   def do_POST(self):
    raw=self.rfile.read(int(self.headers.get('Content-Length','0')))
    if self.path.endswith('/protocol/openid-connect/token'):
     import hashlib
     q=urllib.parse.parse_qs(raw.decode());code=authcodes.pop(q.get('code',[''])[0],None)
     if not code:return self.send(400,{'error':'invalid_grant'})
     challenge=base64.urlsafe_b64encode(hashlib.sha256(q.get('code_verifier',[''])[0].encode()).digest()).decode().rstrip('=')
     if challenge!=code['challenge']:return self.send(400,{'error':'invalid_verifier'})
     return self.send(200,{'access_token':tokens[code['user']],'expires_in':7200,'token_type':'Bearer'})
    if self.path.startswith('/api/v1/') or self.path.startswith('/api/nextdeveloper/'):
     return self.proxy('POST',api+self.path,raw)
    body=json.loads(raw or '{}')
    try:
     if self.path=='/v1/github/resolve-head':return self.send(200,{'repositoryRef':body['repositoryRef'],'headSha':sha,'defaultBranch':'main'})
     if self.path=='/v1/delivery/source':return self.send(200,delivery_bridge.scoped_source(body['repositoryRef'],body['sourceRevision'],body['workspacePath']))
     if self.path=='/v1/delivery/candidate':return self.send(200,delivery_bridge.candidate(body))
     if self.path=='/nh/api/v1/oversight/evaluate':counts['evaluations']+=1;return self.send(500,{})
     if self.path=='/api/nextai/gateway/v1/providers/fixture-producer/generate':
      if body['purpose']=='developer_assist':
       if args.live_local_ai:return self.send(200,live_generate(body))
       text=json.dumps({'testCommand':'python3 -m unittest discover -s tests -v','files':[{'path':'src/calculator.py','content':'def add(a, b):\n    return a + b\n'},{'path':'tests/test_calculator.py','content':'import unittest\nfrom src.calculator import add\nclass TestAdd(unittest.TestCase):\n def test_add(self): self.assertEqual(add(2,3),5)\n'}]})
      else:text='Acceptance fixture specialist draft. Human review is required. Preserve existing product boundaries.'
      return self.send(200,{'text':text,'modelId':'deterministic-contract-fixture','requestId':uuid.uuid4().hex,'connectionId':'fixture','requiresHumanReview':True,'verified':False,'executedActions':[]})
     return self.send(404,{})
    except Exception as error:
     print('Fixture upstream error: '+self.path+' '+type(error).__name__+' '+str(getattr(error,'code','')),flush=True)
     return self.send(422,{'error':type(error).__name__})
  summary={'uiUrl':base,'apiUrl':api,'nextProjectUrl':np,'institutionId':institution}
  server=http.server.ThreadingHTTPServer(('127.0.0.1',ui_port),Handler);threading.Thread(target=server.serve_forever,daemon=True).start()
  def docker_run(name,*options):
   resources.append(name);return command('docker','run','-d','--name',name,*options)
  def envs(values):return [item for k,v in values.items() for item in ('-e',k+'='+str(v))]
  def wait(url):
   for _ in range(100):
    try:request(url);return
    except Exception:time.sleep(.5)
   raise RuntimeError('Candidate service did not become healthy')
  try:
   network=prefix+'-data';runner_network=prefix+'-runner';networks.extend([network,runner_network])
   command('docker','network','create',network);command('docker','network','create','--internal',runner_network)
   build=temp/'build';build.mkdir();jar=next((ROOT/'service/target').glob('nextdeveloper-service-*.jar'))
   for kind,path in [('developer',jar),('project',Path(args.nextproject_jar))]:
    import shutil
    shutil.copyfile(path,build/'app.jar');(build/'Dockerfile').write_text('FROM hcc/nextdeveloper:local\nCOPY --chown=10001:10001 app.jar /app/nextdeveloper-service.jar\n')
    image='nd-acceptance/'+kind+':'+prefix;images.append(image)
    command('docker','build','--pull=false','-q','-t',image,str(build),timeout=240)
   pg=prefix+'-db';docker_run(pg,'--network',network,'--network-alias','db','--tmpfs','/var/lib/postgresql/data','-e','POSTGRES_HOST_AUTH_METHOD=trust','-e','POSTGRES_USER=app','-e','POSTGRES_DB=developer','postgres:17-alpine@sha256:f9cf3e1f0066f0eb0c48707d864f0ac5941e9ff454a072077d97a4d278d07d73')
   for _ in range(50):
    if command('docker','exec',pg,'pg_isready','-U','app',check=False).endswith('accepting connections'):break
    time.sleep(.3)
   command('docker','exec',pg,'createdb','-U','app','project')
   host='http://host.docker.internal:'+str(ui_port)
   jwks=host+'/id/realms/test/protocol/openid-connect/certs';issuer=base+'/id/realms/test'
   docker_run(prefix+'-project','--network',network,'--network-alias','project','--add-host','host.docker.internal:host-gateway','-p','127.0.0.1:'+str(np_port)+':8080',*envs({'PORT':'8080','DATABASE_URL':'jdbc:postgresql://db/project','DB_USER':'app','DB_PASSWORD':'','ISSUER_URI':issuer,'JWKS_URI':jwks,'INSTITUTION_ID':institution}),images[1]);wait(np+'/actuator/health')
   docker_run(prefix+'-runner','--network',runner_network,'--network-alias','runner','--read-only','--tmpfs','/tmp:size=64m','--cap-drop=ALL','--security-opt=no-new-privileges','hcc/nextdeveloper-test-runner:local')
   values={'SPRING_DATASOURCE_URL':'jdbc:postgresql://db/developer','SPRING_DATASOURCE_USERNAME':'app','SPRING_DATASOURCE_PASSWORD':'',
    'NEXTDEVELOPER_OIDC_ENABLED':'true','NEXTDEVELOPER_ISSUER_URI':issuer,'SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI':jwks,
    'ND_SEED_SYNTHETIC_ACTORS':'false','NEXTPROJECT_API_URL':'http://project:8080','NEXTAI_API_URL':host,'NEXTAI_TOKEN_FILE':'/run/nextai-fixture-token',
    'NEXTAI_CENTRAL_ONLY':'true','NEXTHUMAN_API_URL':host+'/nh','NEXTDEVELOPER_CLI_BRIDGE_URL':host,'NEXTDEVELOPER_CLI_BRIDGE_TOKEN':'acceptance-bridge','ND_TEST_RUNNER_URL':'http://runner:8090','ND_JOBS_ENABLED':'true'}
   docker_run(prefix+'-developer','--network',network,'--add-host','host.docker.internal:host-gateway','-p','127.0.0.1:'+str(api_port)+':8080','--read-only','--tmpfs','/tmp:size=256m','-v',str(fixture_token)+':/run/nextai-fixture-token:ro',*envs(values),images[0]);command('docker','network','connect',runner_network,prefix+'-developer');wait(api+'/actuator/health')
   project=request(np+'/api/nextproject/projects',{'title':'Calculator project','problem':'Implement add(a,b) in Python standard library with a real unittest proving 2+3 equals 5. Preserve all other applications.','baseline':'A repository with an existing sibling product','expectedBenefit':'A working, independently reviewed calculator example','reason':'Explicit isolated developer acceptance test'},tokens['operator'],{'Idempotency-Key':str(uuid.uuid4())})
   summary['projectId']=project['id']
   intake={'repositoryRef':'human-centered-computing/fixture-product','canonicalModule':'NextCode','workspacePath':'DemoApp','developmentMode':'AI','clarification':'Use src/calculator.py and tests/test_calculator.py; small complete files only.','acceptanceCriteria':'Calling add(2,3) returns 5 and the unittest passes.','approvedScope':'DemoApp directory only','dataClassification':'INTERNAL','budgetLimitUsd':1,'timeLimitMinutes':20}
   created=request(api+'/api/v1/projects/'+project['id']+'/tasks',intake,tokens['operator'],{'Idempotency-Key':str(uuid.uuid4())});task=created['taskId'];summary['taskId']=task
   request(api+'/api/v1/tasks/'+task+'/scope',{'rationale':'Authorized isolated acceptance scope'},tokens['operator'])
   for role in ['ORCHESTRATOR','ANALYST','HUMAN_CENTERED_TRANSFORMATION_ARCHITECT','OPEN_SOURCE_SPECIALIST','ARCHITECT','UX_UI_DESIGNER','DEVELOPER']:
    started=request(api+'/api/v1/tasks/'+task+'/jobs',{'operation':'DELIVERY_ADVANCE','producerProviderId':'fixture-producer','reviewerProviderId':'human-review','maxRounds':3},tokens['operator'],{'Idempotency-Key':str(uuid.uuid4())})
    deadline=time.time()+600
    while time.time()<deadline:
     job=request(api+started['statusUrl'],token=tokens['operator'])
     if job['state'] not in ('QUEUED','RUNNING'):break
     time.sleep(.7)
    if job['state']!='SUCCEEDED':raise RuntimeError('Stage '+role+' failed: '+str(job.get('error_message')))
    result=json.loads(job['result_json']);assert result['role']==role
    request(api+'/api/v1/tasks/'+task+'/module-reports/'+result['reportId']+'/decision',{'approved':True,'rationale':'Independent fixture reviewer checked this exact report'},tokens['reviewer'])
    print('PASS stage '+role,flush=True)
   detail=request(api+'/api/v1/tasks/'+task,token=tokens['operator']);run=detail['pipelineRuns'][0]
   assert run['workspaceMode']=='REAL_REPOSITORY' and run['status']=='READY_FOR_HUMAN_APPROVAL'
   assert 'DemoApp/' in run['unifiedDiff'] and 'sibling.bin' not in run['unifiedDiff']
   envelope=json.loads(run['generatedFilesJson']);assert envelope['workspacePath']=='DemoApp'
   assert 'test' in run['testOutput'].lower();assert counts['evaluations']==0
   summary.update(status='PASS',candidateCommit=run['finalCommitSha'],liveLocalAi=bool(args.live_local_ai),apiContainer=prefix+'-developer',testOutput=run['testOutput'][-1500:])
   Path('/tmp/nd-project-acceptance-info.json').write_text(json.dumps(summary));print(json.dumps(summary),flush=True)
   if args.serve:
    while not stop.wait(1):pass
  finally:
   server.shutdown()
   for name in reversed(resources):command('docker','rm','-f',name,check=False)
   for network in reversed(networks):command('docker','network','rm',network,check=False)
   for image in images:command('docker','image','rm',image,check=False)
if __name__=='__main__':main()
