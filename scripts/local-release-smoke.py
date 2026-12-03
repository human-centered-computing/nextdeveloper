#!/usr/bin/env python3
"""Opt-in local Docker smoke test. Uses unique nd-smoke-* resources; never touches live services."""
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import urllib.request
import uuid

REPO=Path(__file__).resolve().parents[1]

def command(*argv, check=True):
    p=subprocess.run(argv,capture_output=True,text=True,timeout=180)
    if check and p.returncode:raise RuntimeError(p.stderr[-500:])
    return p.stdout.strip()


def main():
    service='nd-smoke-'+uuid.uuid4().hex[:10]
    base='hcc/nextdeveloper-test-runner:local'
    command('docker','image','inspect',base)
    with socket.socket() as s:
        s.bind(('127.0.0.1',0));port=s.getsockname()[1]
    tags=[]
    with tempfile.TemporaryDirectory(prefix='nd-release-smoke-') as temp:
        root=Path(temp);product=root/'product';product.mkdir()
        command('git','init','-q',str(product));command('git','-C',str(product),'config','user.name','Smoke');command('git','-C',str(product),'config','user.email','smoke@example.invalid')
        (product/'app.py').write_text('''from http.server import BaseHTTPRequestHandler,HTTPServer
class Handler(BaseHTTPRequestHandler):
 def do_GET(self):
  self.send_response(200 if self.path == '/health' else 404);self.end_headers();self.wfile.write(b'healthy')
HTTPServer(('0.0.0.0',8080),Handler).serve_forever()
''')
        (product/'Dockerfile').write_text('FROM '+base+'\nWORKDIR /app\nCOPY app.py /app/smoke_app.py\nENTRYPOINT ["python3","/app/smoke_app.py"]\n')
        env=os.environ.copy();env.update(ND_RELEASE_SERVICE=service,ND_RELEASE_PORT=str(port),ND_RELEASE_STATE_DIR=str(root/'state'))
        driver=[sys.executable,str(REPO/'scripts/release_docker_driver.py')]
        def action(kind,sha,request,check=True):
            body={'action':kind,'commitSha':sha,'requestId':request,'workspace':str(product),'repositoryRef':'human-centered-computing/smoke-product'}
            p=subprocess.run(driver,input=json.dumps(body),text=True,capture_output=True,env=env,timeout=300)
            if check and p.returncode:raise RuntimeError(p.stderr[-500:])
            return p
        try:
            command('git','-C',str(product),'add','.');command('git','-C',str(product),'commit','-qm','first')
            first=command('git','-C',str(product),'rev-parse','HEAD');tags.append(service+':'+first)
            action('verify',first,'verify-first');action('deploy',first,'deploy-first')
            with urllib.request.urlopen('http://127.0.0.1:'+str(port)+'/health') as r:assert r.status==200
            (product/'app.py').write_text((product/'app.py').read_text()+'\n# Unique second smoke candidate\n')
            command('git','-C',str(product),'add','.');command('git','-C',str(product),'commit','-qm','second')
            second=command('git','-C',str(product),'rev-parse','HEAD');tags.append(service+':'+second)
            action('verify',second,'verify-second')
            # Remove only our second candidate image to simulate an unavailable verified artifact.
            command('docker','image','rm',tags[-1])
            failed=action('deploy',second,'deploy-second',False);assert failed.returncode!=0
            receipt=json.loads(action('rollback',second,'deploy-second').stdout)
            assert receipt['status']=='ROLLED_BACK'
            with urllib.request.urlopen('http://127.0.0.1:'+str(port)+'/health') as r:assert r.status==200
            print('PASS: actual Docker build, health, deployment, failed second release and previous-container rollback')
        finally:
            for name in [service,service+'-previous'] + ([service+'-verify-'+first[:8]] if 'first' in locals() else []):
                command('docker','rm','-f',name,check=False)
            if 'second' in locals():command('docker','rm','-f',service+'-verify-'+second[:8],check=False)
            for tag in tags:command('docker','image','rm',tag,check=False)

if __name__=='__main__':main()
