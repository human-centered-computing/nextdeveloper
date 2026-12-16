(function (root, factory) {
  if (typeof module !== "undefined" && module.exports) {
    module.exports = factory(require("./catalog.json"));
  } else {
    fetch("./catalog.json",{credentials:"omit",referrerPolicy:"no-referrer"})
      .then(response=>{if(!response.ok)throw new TypeError("Catalog unavailable");return response.json();})
      .then(catalog=>factory(catalog).wire(document))
      .catch(()=>{document.getElementById("catalog-status").textContent="Module catalog unavailable / Modül kataloğu kullanılamıyor.";});
  }
})(globalThis, (catalog) => {
  "use strict";
  const locale = {
    en: {
      language:"Language", title:"Set up your development workspace",
      intro:"Choose one or more modules. Review the default environment and their extra dependencies before running the approved installer on your computer.",
      boundary:"This GitHub Pages guide cannot run Docker, sign you in, install packages or read your computer. Run the approved command yourself in Terminal. Never paste passwords or private wizard links here.",
      chooseTitle:"1. Choose the modules to develop",
      chooseHelp:"The default modules are installed by the approved NextSetup profile. They cannot be deselected.",
      target:"Target modules",base:"Default environment · fixed",required:"Development workspace · required",extra:"Additional dependencies · transitive",
      prepareTitle:"2. Check your desktop",platform:"Operating system",
      installTitle:"3. Install in Terminal",
      installHelp:"Read the plan first. Use the guided installer on this desktop, choose an authorized profile, and approve installation in its private local wizard. An existing profile should not be reinstalled to fix a missing module.",
      official:"Open the official NextSetup installer",release:"Pinned desktop release",
      confirm:"I will review the selected local profile and run this command myself.",
      coreCommand:"Desktop planner · start approved core/profile",copy:"Copy start command",
      desktopFiles:"Desktop planner files",downloadsHelp:"Download both files into the same folder, open Terminal in that folder, and copy the selected-module plan command. The plan does not start Docker.",
      copyPlan:"Copy plan command",alternate:"Alternative: official pinned Mac command",
      localWizard:"Open the full “Private local wizard” URL printed in Terminal on the same computer. Keep Terminal open. Do not share that URL.",
      startTitle:"4. Verify and start development",
      verifyRoute:"Open NextDeveloper using the link below and sign in through the configured NextID realm with an account already authorized for the selected institution.",
      verifyDeps:"Verify the selected module and dependencies in the local environment. A page opening or a green container alone does not prove that NextProject, NextAI or NextShield operations work.",
      workflow:"Select an authorized project, or create a project if your role allows it. Start Analysis in NextDeveloper. Review the exact locally tested revision before any GitHub publication.",
      open:"Open NextDeveloper on this desktop",workspace:"Open the local Workspace",
      empty:"If no project appears or a module is unavailable, check its authorized profile. This page creates no real project, account or role and never enables publication.",
      source:"NextDeveloper source",roadmap:"NextDeveloper analysis",
      none:"No additional dependency beyond the defaults.",
      selected:"Selected targets",select:"Choose at least one target.",unverified:"This is a dependency plan. The current official launcher installs its approved profile, not this selected-module bundle. Missing or unverified modules stay blocked.",
      mac:"Use Terminal on this Mac with local Docker Desktop open.",
      windows:"Use the official NextSetup Windows launcher with Docker Desktop WSL2 integration. The Mac command is unavailable here.",
      linux:"Use the official NextSetup Linux guide. This page does not provide a verified Linux desktop install for the selected environment.",
      hidden:"Confirm you will review and run the installer to reveal the Mac command.",
      ready:"The official release is pinned and checked before launch. This is the core/profile installer, not an automatic installation of the selected target.",
      notMac:"Use the official platform-specific instructions above; no alternate command is generated.",
      copied:"Command copied.",manual:"Clipboard unavailable. Select and copy the command manually."
    },
    tr: {
      language:"Dil",title:"Geliştirme ortamınızı kurun",
      intro:"Bir veya daha fazla modül seçin. Onaylı kurucuyu bilgisayarınızda çalıştırmadan önce varsayılan ortamı ve ek bağımlılıkları inceleyin.",
      boundary:"Bu GitHub Pages sayfası Docker çalıştıramaz, oturum açamaz, kurulum yapamaz veya bilgisayarınızı okuyamaz. Onaylı komutu Terminal’de kendiniz çalıştırın. Parolanızı ve özel sihirbaz bağlantınızı buraya yapıştırmayın.",
      chooseTitle:"1. Geliştireceğiniz modülleri seçin",
      chooseHelp:"Varsayılan modüller onaylı NextSetup profiliyle kurulur ve seçimden çıkarılamaz.",
      target:"Hedef modüller",base:"Varsayılan ortam · sabit",required:"Geliştirme çalışma alanı · zorunlu",extra:"Ek bağımlılıklar · dolaylı olanlar dahil",
      prepareTitle:"2. Masaüstünü kontrol edin",platform:"İşletim sistemi",
      installTitle:"3. Terminal’de kurun",
      installHelp:"Önce planı inceleyin. Bu masaüstünde kurucuyu açın, yetkili profili seçin ve özel yerel sihirbazdan kurulumu onaylayın. Eksik bir modül için çalışan profili baştan kurmayın.",
      official:"Resmî NextSetup kurucusunu aç",release:"Sabit masaüstü sürümü",
      confirm:"Yerel profili inceleyip kurulum komutunu kendim çalıştıracağım.",
      coreCommand:"Masaüstü planlayıcısı · onaylı çekirdek/profili başlat",copy:"Başlatma komutunu kopyala",
      desktopFiles:"Masaüstü planlayıcı dosyaları",downloadsHelp:"İki dosyayı aynı klasöre indirin. Terminal’i o klasörde açıp seçili modüllerin plan komutunu çalıştırın. Plan Docker’ı başlatmaz.",
      copyPlan:"Plan komutunu kopyala",alternate:"Alternatif: sabit sürümlü resmî Mac komutu",
      localWizard:"Terminal’de yazılan “Private local wizard” bağlantısının tamamını aynı bilgisayarda açın. Terminal’i açık tutun. Bağlantıyı paylaşmayın.",
      startTitle:"4. Doğrulayın ve geliştirmeye başlayın",
      verifyRoute:"Aşağıdaki bağlantıdan NextDeveloper’ı açın; seçili kurumda yetkili hesabınızla yapılandırılmış NextID üzerinden oturum açın.",
      verifyDeps:"Seçilen modülü ve bağımlılıklarını yerelde doğrulayın. Sayfanın açılması veya konteynerin yeşil görünmesi NextProject, NextAI ve NextShield işlevlerinin çalıştığını tek başına göstermez.",
      workflow:"Yetkili bir projeyi seçin veya rolünüz izin veriyorsa yeni proje oluşturun. NextDeveloper’da Analiz ile başlayın. GitHub yayını öncesi yerelde test edilmiş kesin revizyonu inceleyin.",
      open:"Bu masaüstünde NextDeveloper’ı aç",workspace:"Yerel Çalışma Alanını aç",
      empty:"Proje görünmüyorsa veya modül kullanılamıyorsa yetkili profili kontrol edin. Bu sayfa gerçek proje, hesap veya rol oluşturmaz ve yayın açmaz.",
      source:"NextDeveloper kaynak kodu",roadmap:"NextDeveloper analizi",
      none:"Varsayılanlar dışında ek bağımlılık yok.", selected:"Seçilen hedefler", select:"En az bir hedef seçin.",
      unverified:"Bu bir bağımlılık planıdır. Mevcut resmî kurucu, seçili modül paketini değil onaylı profili kurar. Eksik veya doğrulanmamış modüller kapalı kalır.",
      mac:"Bu Mac’te Docker Desktop açıkken Terminal’i kullanın.",
      windows:"Docker Desktop WSL2 entegrasyonuyla resmî NextSetup Windows başlatıcısını kullanın. Mac komutu burada gösterilmez.",
      linux:"Resmî NextSetup Linux rehberini kullanın. Seçili ortam için bu sayfada doğrulanmış Linux masaüstü kurulumu yok.",
      hidden:"Mac komutunu görmek için kurucuyu inceleyip kendiniz çalıştıracağınızı onaylayın.",
      ready:"Resmî sürüm sabitlendi; başlamadan önce sağlama toplamı denetlenir. Bu, çekirdek/profil kurucusudur; seçilen hedefi otomatik kurmaz.",
      notMac:"Yukarıdaki resmî platform rehberini kullanın; burada başka komut üretilmez.",
      copied:"Komut kopyalandı.",manual:"Panoya erişilemedi. Komutu seçip elle kopyalayın."
    }
  };
  function dependencyPlan(selected, profile = catalog) {
    const targets=Array.isArray(selected)?[...new Set(selected)]:[selected];
    if (!targets.length || !targets.every(target=>typeof target==="string" &&
      /^next[a-z0-9]{1,32}$/.test(target)&&profile.targets.includes(target))) throw new TypeError("Unknown module");
    const completed = new Set();
    const visiting = new Set();
    const ordered = [];
    const visit = id => {
      if (completed.has(id)) return;
      if (visiting.has(id)) throw new TypeError("Dependency cycle");
      if (!Object.hasOwn(profile.requirements,id)) throw new TypeError("Unknown dependency");
      visiting.add(id);
      profile.requirements[id].forEach(visit);
      visiting.delete(id);
      completed.add(id);
      ordered.push(id);
    };
    // A stable order gives CLI and browser the same dependency preview.
    const required=profile.workspaceRequired||[];
    profile.defaults.forEach(visit);
    required.forEach(visit);
    profile.targets.filter(id=>targets.includes(id)).forEach(visit);
    const extras=ordered.filter(id=>!targets.includes(id) && !profile.defaults.includes(id) && !required.includes(id));
    return Object.freeze({targets,defaults:[...profile.defaults],required:[...required],extras,ordered});
  }
  function plannerCommand(selected, startCore=false) {
    const chosen=dependencyPlan(selected);
    const flags=catalog.targets.filter(id=>chosen.targets.includes(id)).flatMap(id=>["--module",id]);
    return ["python3","./nextdeveloper-setup.py",...flags,...(startCore?["--start-core"]:[])].join(" ");
  }
  function macGuidedCommand() {
    const {version,repo,sha256}=catalog.guided;
    if (repo!=="https://github.com/human-centered-computing/NextSetup" || !/^\d+\.\d+\.\d+$/.test(version)
        || !/^[0-9a-f]{64}$/.test(sha256)) throw new TypeError("Unexpected official desktop recipe");
    const archive="hc-nextsetup-"+version+"-guided.tar.gz";
    const url=repo+"/releases/download/hc-nextsetup-v"+version+"/"+archive;
    return [
      "(", "  set -e", '  test "$(uname -s)" = Darwin',
      '  test -z "${DOCKER_HOST:-}" && test -z "${DOCKER_CONTEXT:-}" || exit 1',
      '  docker_ctx="$(docker context show)"',
      '  endpoint="$(docker context inspect --format \'{{.Endpoints.docker.Host}}\' "$docker_ctx")"',
      '  case "$endpoint" in unix:///*) ;; *) exit 1 ;; esac',
      "  docker info >/dev/null", "  docker compose version >/dev/null", "  python3 --version",
      '  setup_dir="$(mktemp -d)"', '  cd "$setup_dir"',
      '  curl -fLSs --proto "=https" --proto-redir "=https" "'+url+'" -o "'+archive+'"',
      '  printf "%s  %s\\n" "'+sha256+'" "'+archive+'" > SHA256SUMS',
      "  if command -v shasum >/dev/null 2>&1; then shasum -a 256 -c SHA256SUMS; else sha256sum -c SHA256SUMS; fi",
      '  tar -xzf "'+archive+'"', "  cd NextSetup", "  exec python3 bootstrap/guided.py", ")"
    ].join("\n");
  }
  function wire(doc) {
    const $=id=>doc.getElementById(id);
    const lang=$("lang"), modules=$("modules"), platform=$("platform"), ok=$("approved");
    const command=$("command"), copy=$("copy"), planCommand=$("plan-command"), copyPlan=$("copy-plan");
    const label=id=>catalog.labels[id]||id;
    $("catalog-status").hidden=true;
    const choices=catalog.targets.map(id=>{
      const control=doc.createElement("input");
      control.type="checkbox"; control.name="module"; control.value=id; control.checked=id==="nextdeveloper";
      const item=doc.createElement("label");
      item.className="target-option"; item.append(control,doc.createTextNode(" "+label(id)));
      modules.append(item);
      return control;
    });
    function renderList(el, entries) {
      el.replaceChildren(...entries.map(value=>{
        const li=doc.createElement("li");li.textContent=value;return li;
      }));
    }
    const change=()=>{
      const text=locale[lang.value]||locale.en;
      doc.documentElement.lang=lang.value==="tr"?"tr":"en";
      doc.querySelectorAll("[data-i18n]").forEach(el=>{el.textContent=text[el.dataset.i18n];});
      const selected=choices.filter(input=>input.checked).map(input=>input.value);
      renderList($("defaults"),catalog.defaults.map(label));
      renderList($("required"),catalog.workspaceRequired.map(label));
      if (selected.length) {
        const plan=dependencyPlan(selected);
        renderList($("dependencies"),plan.extras.length?plan.extras.map(label):[text.none]);
        $("recipe").textContent=text.selected+": "+plan.targets.map(label).join(", ")+". "+text.unverified;
      } else {
        renderList($("dependencies"),[]);
        $("recipe").textContent=text.select;
      }
      $("platform-help").textContent=text[platform.value]||text.notMac;
      planCommand.textContent=selected.length?plannerCommand(selected):"";
      planCommand.hidden=!selected.length;
      copyPlan.disabled=!selected.length;
      $("plan-copy-status").textContent="";
      const supportedPlatform=platform.value==="mac";
      const show=supportedPlatform&&ok.checked&&selected.length>0;
      command.textContent=show?plannerCommand(selected,true):"";
      $("official-alternative").hidden=!show;
      $("official-command").textContent=show?macGuidedCommand():"";
      command.hidden=!show; copy.disabled=!show;
      $("install-status").textContent=!selected.length?text.select:!supportedPlatform?text.notMac:show?text.ready:text.hidden;
      $("copy-status").textContent="";
    };
    [lang,platform,ok,...choices].forEach(el=>el.addEventListener("change",change));
    function copyHandler(button, contents, status) {
      button.addEventListener("click",async()=>{
        if (button.disabled) return;
        const text=locale[lang.value]||locale.en;
        try { await navigator.clipboard.writeText(contents.textContent); status.textContent=text.copied; }
        catch { status.textContent=text.manual; contents.focus(); }
      });
    }
    copyHandler(copy,command,$("copy-status"));
    copyHandler(copyPlan,planCommand,$("plan-copy-status"));
    change();
  }
  return Object.freeze({dependencyPlan,plannerCommand,macGuidedCommand,wire});
});
