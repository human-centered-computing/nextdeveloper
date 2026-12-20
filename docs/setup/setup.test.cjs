const { test }=require("node:test");
const assert=require("node:assert/strict");
const { spawnSync }=require("node:child_process");
const fs=require("node:fs");
const path=require("node:path");
const app=require("./setup.js"), catalog=require("./catalog.json");

test("default profile is fixed; selected targets and imports are disjoint",()=>{
  assert.deepEqual(app.dependencyPlan("nextdeveloper"),{
    targets:["nextdeveloper"],defaults:["nextlife","nextdesign","nextid","postgresql"],
    required:["nextdeveloper"],extras:["nextproject","nextshield","nextai"],
    ordered:["nextdesign","postgresql","nextid","nextlife","nextproject","nextshield","nextai","nextdeveloper"],
    pending:[],newModule:""
  });
  assert.equal(app.dependencyPlan("nextid").ordered.filter(id=>id==="nextid").length,1);
});
test("multiple target choices produce one stable union, without duplicate installs",()=>{
  const p=app.dependencyPlan(["nextai","nextdeveloper","nextai"]);
  assert.deepEqual(p.extras,["nextproject","nextshield"]);
  assert.deepEqual(p.ordered,["nextdesign","postgresql","nextid","nextlife","nextproject","nextshield","nextai","nextdeveloper"]);
  const notification=app.dependencyPlan("nextnotify");
  assert.deepEqual(notification.required,["nextdeveloper"]);
  assert.equal(notification.ordered.at(-1),"nextnotify");
  assert.equal(notification.ordered.filter(id=>id==="nextdeveloper").length,1);
});
test("unknown identifiers, nonexistent dependencies, and cycles fail closed",()=>{
  assert.throws(()=>app.dependencyPlan(["nextdeveloper","; bash"]));
  assert.throws(()=>app.dependencyPlan([]));
  assert.throws(()=>app.dependencyPlan(["nextnew"],{targets:["nextnew"],defaults:[],requirements:{nextnew:["missing"]}}),/Unknown dependency/);
  assert.throws(()=>app.dependencyPlan(["nextnew"],{targets:["nextnew"],defaults:[],requirements:{nextnew:["nextalt"],nextalt:["nextnew"]}}),/cycle/);
});
test("planner command only passes closed selected ids and optional explicit start flag",()=>{
  assert.equal(app.plannerCommand(["nextai","nextdeveloper","nextai"]),
    "python3 ./nextdeveloper-setup.py --module nextdeveloper --module nextai");
  assert.equal(app.plannerCommand(["nextshield"],true),"python3 ./nextdeveloper-setup.py --module nextshield --start-core");
});
test("official Mac launcher pins release and verifies digest before extraction",()=>{
  const command=app.macGuidedCommand();
  assert.equal(spawnSync("bash",["-n"],{input:command,encoding:"utf8"}).status,0);
  assert.match(command,/https:\/\/github.com\/human-centered-computing\/NextSetup\/releases\/download\/hc-nextsetup-v0\.2\.6\//);
  assert.match(command,/6e3b338070f4a4db55fce353d14f55e0e608c29bc07459969a853c011fddd43d/);
  assert.ok(command.indexOf("shasum -a 256 -c")<command.indexOf("tar -xzf"));
  assert.ok(command.indexOf("tar -xzf")<command.indexOf("exec python3 bootstrap/guided.py"));
  assert.match(command,/unix:\/\/\/\*/);
});
test("static export references only known local assets and exact desktop paths",()=>{
  const html=fs.readFileSync(path.join(__dirname,"index.html"),"utf8");
  for (const file of ["setup.js","setup.css","catalog.json","nextdeveloper-setup.py"]) assert.ok(fs.existsSync(path.join(__dirname,file)));
  assert.match(html,/href="http:\/\/nextlife\.localhost\/nextdeveloper"/);
  assert.match(html,/href="http:\/\/nextlife\.localhost\/nextdeveloper\/alt-calisma"/);
  assert.doesNotMatch(html,/\/Users\/|localhost:\d+|https?:\/\/.*\.harran\.edu\.tr|<input[^>]+type="password"/i);
  assert.equal((html.match(/<script\b/g)||[]).length,1);
  assert.match(html,/script defer src="setup\.js"/);
});

test("browser and desktop planner calculate the same selected-module installation order",()=>{
  const chosen=["nextnotify","nextsupport","nextcode"];
  const command=app.plannerCommand(chosen,false,"nextsampletest").split(" ");
  const run=spawnSync(command[0],command.slice(1),{
    cwd:__dirname,encoding:"utf8",env:{...process.env,PYTHONDONTWRITEBYTECODE:"1"}
  });
  assert.equal(run.status,0,run.stderr);
  const desktop=JSON.parse(run.stdout);
  const browser=app.dependencyPlan(chosen,catalog,"nextsampletest");
  assert.deepEqual(desktop.desktopInstallOrder,browser.ordered);
  assert.deepEqual(desktop.requiredWorkspaceModules,browser.required);
  assert.deepEqual(desktop.dependencyReviewPending,browser.pending);
  assert.equal(desktop.newModuleIntent,browser.newModule);
});

test("all HCC locales have complete static, accessibility, and interactive copy",()=>{
  const hcc=["en","tr","de","ar","ku","es","ja","zh-CN","fr","ru"];
  assert.deepEqual(app.supported,hcc);
  const html=fs.readFileSync(path.join(__dirname,"index.html"),"utf8");
  const keys=Object.keys(app.locale.en).sort();
  for (const id of hcc) {
    const pack=app.locale[id];
    assert.equal(app.resolveLocale(id).dir,id==="ar"?"rtl":"ltr");
    assert.deepEqual(Object.keys(pack).sort(),keys);
    assert.ok(Object.values(pack).every(value=>typeof value==="string"&&value.trim().length));
    assert.match(html,new RegExp('option value="'+id+'"'));
    if(id!=="en")assert.notEqual(pack.boundary,app.locale.en.boundary);
  }
  for(const [,key] of html.matchAll(/data-i18n(?:-aria)?="([^"]+)"/g))assert.ok(keys.includes(key),key);
  assert.equal(app.resolveLocale("invalid").lang,"en");
  assert.equal(app.resolveLocale("invalid").t("copy"),app.locale.en.copy);
  for(const [,attrs] of html.matchAll(/<pre([^>]*)>/g))assert.match(attrs,/dir="ltr"/);
});

test("unreviewed catalog targets and new module are plan intents, never install order",()=>{
  const plan=app.dependencyPlan(["nextcode","nextsupport"],catalog," NextExample ");
  assert.ok(plan.targets.includes("nextcode"));
  assert.ok(plan.ordered.includes("nextsupport"));
  assert.ok(!plan.ordered.includes("nextcode")&&!plan.ordered.includes("nextexample"));
  assert.deepEqual(plan.pending,["nextcode","nextexample"]);
  assert.equal(app.plannerCommand([],false,"NextExample"),"python3 ./nextdeveloper-setup.py --new-module nextexample");
  for(const unsafe of ["nextai","next","next;touch","https://example.invalid","next-foo","nëxtfoo"]) {
    assert.throws(()=>app.plannerCommand([],false,unsafe),/Invalid new module/);
  }
  assert.ok(catalog.targets.length>=50);
});

test("switching language updates RTL and labels without changing selected modules, consent or commands",()=>{
  class El {
    constructor(value="") { this.value=value;this.dataset={};this.children=[];this.listeners={};this.attrs={};this.textContent=""; }
    addEventListener(name,fn) { this.listeners[name]=fn; }
    setAttribute(name,val) { this.attrs[name]=val; }
    append(...elements) { this.children.push(...elements); }
    replaceChildren(...elements) { this.children=elements; }
    trigger(name) { this.listeners[name]?.(); }
  }
  const html=fs.readFileSync(path.join(__dirname,"index.html"),"utf8");
  const els=new Map([...html.matchAll(/id="([^"]+)"/g)].map(([,id])=>[id,new El()]));
  els.get("lang").value="en";els.get("platform").value="mac";
  const heading=new El();heading.dataset.i18n="title";
  const label=new El();label.dataset.i18nAria="language";
  const doc={
    documentElement:{}, getElementById:id=>els.get(id),
    createElement:()=>new El(),createTextNode:value=>({textContent:value}),
    querySelectorAll:selector=>selector==="[data-i18n]"?[heading]:[label]
  };
  app.wire(doc);
  const modules=els.get("module-options");
  assert.equal(modules.children.length,catalog.targets.length);
  assert.deepEqual(els.get("module-sources").children.map(item=>item.children[0].href), [
    "https://github.com/human-centered-computing/nextdeveloper"
  ]);
  const find=id=>modules.children.find(item=>item.children[0].value===id).children[0];
  const unreviewed=find("nextcode");unreviewed.checked=true;unreviewed.trigger("change");
  assert.equal(els.get("module-sources").children.some(item=>item.children[0].textContent==="NextCode"),
    Boolean(app.moduleSource("nextcode")));
  const onboarding=els.get("new-on");onboarding.checked=true;onboarding.trigger("change");
  const intent=els.get("new-module");intent.value="NextExample";intent.trigger("input");
  const approve=els.get("approved");approve.checked=true;approve.trigger("change");
  const command=els.get("command").textContent;
  assert.match(command,/--module nextcode --new-module nextexample --start-core/);
  assert.ok(!els.get("module-sources").children.some(item=>item.children[0].href.endsWith("/nextexample")));
  const lang=els.get("lang");lang.value="ar";lang.trigger("change");
  assert.equal(doc.documentElement.dir,"rtl");
  assert.equal(doc.documentElement.lang,"ar");
  assert.equal(heading.textContent,app.locale.ar.title);
  assert.equal(label.attrs["aria-label"],app.locale.ar.language);
  assert.equal(els.get("command").textContent,command);
  assert.equal(els.get("approved").checked,true);
  assert.equal(unreviewed.checked,true);
  assert.match(els.get("dependency-status").textContent,/nextexample/);
  lang.value="fr";lang.trigger("change");
  assert.equal(doc.documentElement.dir,"ltr");
  assert.equal(doc.documentElement.lang,"fr");
  assert.equal(els.get("command").textContent,command);
  intent.value="nextdeveloper";intent.trigger("input");
  assert.equal(els.get("command").hidden,true);
  assert.equal(els.get("copy-plan").disabled,true);
});

test("public clone links only accept a canonical module repository on the fixed GitHub organization",()=>{
  assert.equal(app.moduleSource("nextsetup"),"https://github.com/human-centered-computing/NextSetup");
  assert.equal(app.moduleSource("postgresql"),null);
  assert.equal(app.moduleSource("nextexample"),null);
  for(const name of ["other/nextid","https://example.invalid/nextid","nextid?x=1","nextid#demo","wrong"]) {
    const unsafe={targets:["nextid"],publicSourceRepositories:{nextid:name}};
    assert.equal(app.moduleSource("nextid",unsafe),null);
  }
});
