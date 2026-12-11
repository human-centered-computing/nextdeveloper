#!/usr/bin/env python3
"""Export bounded documentation from committed source; never traverse runtime files or execute source."""
import argparse,hashlib,json,re,subprocess
from pathlib import Path

PRIVATE_KEY_BOUNDARY = re.compile(r'-{5}BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-{5}')

def reject_private_key(content, repository, path):
 if PRIVATE_KEY_BOUNDARY.search(content):
  raise ValueError('Private key in documentation: '+repository+'/'+path)

def git(repo,*args):return subprocess.check_output(['git','-C',str(repo),*args],text=True).strip()
def export(root,output):
 catalog=json.loads((root/'nextconfig/harran.edu.tr/NextLife/module-catalog.json').read_text())
 output.mkdir(parents=True,exist_ok=True);modules=[]
 aliases={'nextvoicecenter':'nextvoice','nextvoiceresponse':'nextvoice'}
 for row in catalog['modules']:
  module=row['module'];slug=module.lower();assert re.fullmatch(r'next[a-z0-9]+',slug)
  repoName=aliases.get(slug,slug);repo=root/repoName;documents=[];sourceRevision=None
  sources=[]
  if (repo/'.git').exists():sources.append((repo,repoName,''))
  roadmap=root/'nextroadmap'
  if (roadmap/module).is_dir():sources.append((roadmap,'nextroadmap',module+'/'))
  for source,name,prefix in sources:
   revision=git(source,'rev-parse','HEAD')
   if name==repoName:sourceRevision=revision
   paths=git(source,'ls-tree','-r','--name-only','HEAD').splitlines()
   selected=[]
   for path in paths:
    if prefix:
     if path.startswith(prefix) and Path(path).suffix=='.md' and Path(path).name.startswith(('ANALYSIS','README','INSTITUTION-PRIVACY')):selected.append(path)
    elif re.fullmatch(r'README(?:\.(?:tr|de|ar))?\.md|IMPLEMENTATION\.md|docs/[A-Za-z0-9_.-]+\.(?:md|json)',path):
     if path.endswith('.md') or 'openapi' in path.lower():selected.append(path)
   selected=sorted(selected,key=lambda p:(0 if 'API-USAGE' in p else 1 if 'openapi' in p.lower() else 2 if 'NEXTSHIELD' in p else 3 if 'WORKSPACE' in p else 4 if Path(p).name.startswith('README') else 5,p))[:24]
   for path in selected:
    content=subprocess.check_output(['git','-C',str(source),'show','HEAD:'+path]).decode('utf-8')
    if len(content)>180000:continue
    reject_private_key(content,name,path)
    language=next((lang for lang in ['tr','de','ar'] if path.endswith('.'+lang+'.md')),'en')
    kind='api' if 'openapi' in path.lower() or 'API-USAGE' in path else 'analysis' if prefix else 'guide'
    slugdoc=hashlib.sha256((name+'/'+path).encode()).hexdigest()[:16]
    rawName=slugdoc+('.json' if path.endswith('.json') else '.md')
    folder=output/slug;folder.mkdir(exist_ok=True);(folder/rawName).write_text(content)
    documents.append({'id':slugdoc,'title':next((line.lstrip('# ').strip() for line in content.splitlines() if line.startswith('# ')),Path(path).name),'path':path,'repository':name,'revision':revision,'language':language,'kind':kind,'sourceUrl':f'https://github.com/human-centered-computing/{name}/blob/{revision}/{path}','rawUrl':f'/assets/developer-docs/{slug}/{rawName}','content':content})
  value={'schemaVersion':1,'id':slug,'name':module,'status':row['status'],'repository':repoName if sourceRevision else None,'sourceRevision':sourceRevision,'documents':documents}
  (output/(slug+'.json')).write_text(json.dumps(value,ensure_ascii=False)+'\n')
  modules.append({k:value[k] for k in ['id','name','status','repository','sourceRevision']}|{'documentCount':len(documents),'apiPublished':any(d['kind']=='api' for d in documents)})
 for slug,name,path in [('standards','Software standards','SOFTWARE-STANDARDS.md'),('technology-upgrade','Technology upgrade roadmap','NextLife-Framework/TECHNOLOGY-UPGRADE-PLAN.md')]:
  source=root/'nextroadmap'
  if not (source/'.git').exists():continue
  revision=git(source,'rev-parse','HEAD');content=subprocess.check_output(['git','-C',str(source),'show','HEAD:'+path]).decode('utf-8')
  reject_private_key(content,'nextroadmap',path)
  identifier=hashlib.sha256(('nextroadmap/'+path).encode()).hexdigest()[:16];folder=output/slug;folder.mkdir(exist_ok=True);(folder/(identifier+'.md')).write_text(content)
  document={'id':identifier,'title':name,'path':path,'repository':'nextroadmap','revision':revision,'language':'en','kind':'guide','sourceUrl':f'https://github.com/human-centered-computing/nextroadmap/blob/{revision}/{path}','rawUrl':f'/assets/developer-docs/{slug}/{identifier}.md','content':content}
  value={'schemaVersion':1,'id':slug,'name':name,'status':'published-guidance','repository':'nextroadmap','sourceRevision':revision,'documents':[document]}
  (output/(slug+'.json')).write_text(json.dumps(value,ensure_ascii=False)+'\n');modules.append({k:value[k] for k in ['id','name','status','repository','sourceRevision']}|{'documentCount':1,'apiPublished':False})
 (output/'index.json').write_text(json.dumps({'schemaVersion':1,'modules':modules},ensure_ascii=False,indent=2)+'\n')
 print(f'Exported documentation for {len(modules)} modules; committed Git sources only.')
if __name__=='__main__':
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--root',type=Path,required=True);parser.add_argument('--output',type=Path,required=True);a=parser.parse_args();export(a.root.resolve(),a.output.resolve())
