(function (root, factory) {
  if (typeof module !== "undefined" && module.exports) {
    module.exports = factory(require("./catalog.json"));
  } else {
    fetch("./catalog.json",{credentials:"omit",referrerPolicy:"no-referrer"})
      .then(response=>{if(!response.ok)throw new TypeError("Catalog unavailable");return response.json();})
      .then(catalog=>factory(catalog).wire(document))
      .catch(()=>factory(null).wireCatalogFailure(document));
  }
})(globalThis, (catalog) => {
  "use strict";
  const locale = {
    en: {
      pageTitle:"NextDeveloper · Desktop Setup",desktop:"Desktop",stepsLabel:"Setup steps",catalogLoading:"Loading module catalog…",
      catalogUnavailable:"The module catalog could not be loaded. Refresh the page or use the official NextSetup guide.",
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
      pageTitle:"NextDeveloper · Masaüstü Kurulumu",desktop:"Masaüstü",stepsLabel:"Kurulum adımları",catalogLoading:"Modül kataloğu yükleniyor…",
      catalogUnavailable:"Modül kataloğu yüklenemedi. Sayfayı yenileyin veya resmî NextSetup rehberini kullanın.",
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
  locale["de"] = {
    pageTitle:"NextDeveloper · Desktop-Einrichtung",
    desktop:"Desktop",
    stepsLabel:"Einrichtungsschritte",
    catalogLoading:"Modulkatalog wird geladen…",
    catalogUnavailable:"Modulkatalog nicht verfügbar. Laden Sie die Seite neu oder nutzen Sie die offizielle NextSetup-Anleitung.",
    language:"Sprache",
    title:"Entwicklungsumgebung einrichten",
    intro:"Wählen Sie Module und prüfen Sie die Standardumgebung und alle Abhängigkeiten, bevor Sie den freigegebenen Installer ausführen.",
    boundary:"Diese GitHub-Pages-Seite kann weder Docker ausführen noch sich anmelden, Pakete installieren oder Ihren Computer lesen. Führen Sie den freigegebenen Befehl selbst im Terminal aus. Geben Sie keine Passwörter oder privaten Assistenten-Links ein.",
    chooseTitle:"1. Module für die Entwicklung auswählen",
    chooseHelp:"Das freigegebene NextSetup-Profil installiert die Standardmodule. Sie lassen sich nicht abwählen.",
    target:"Zielmodule",
    base:"Standardumgebung · fest",
    required:"Entwicklungsarbeitsbereich · erforderlich",
    extra:"Zusätzliche Abhängigkeiten · auch indirekte",
    prepareTitle:"2. Desktop prüfen",
    platform:"Betriebssystem",
    installTitle:"3. Im Terminal installieren",
    installHelp:"Prüfen Sie zuerst den Plan. Starten Sie den Assistenten, wählen Sie ein berechtigtes Profil und bestätigen Sie die Installation im privaten lokalen Assistenten. Installieren Sie ein funktionierendes Profil wegen eines fehlenden Moduls nicht neu.",
    official:"Offiziellen NextSetup-Assistenten öffnen",
    release:"Festgelegte Desktop-Version",
    confirm:"Ich prüfe das lokale Profil und führe den Befehl selbst aus.",
    coreCommand:"Desktop-Planer · freigegebenes Kernsystem oder Profil starten",
    copy:"Startbefehl kopieren",
    desktopFiles:"Dateien für den Desktop-Planer",
    downloadsHelp:"Laden Sie beide Dateien in denselben Ordner. Öffnen Sie dort das Terminal und kopieren Sie den Modulplanbefehl. Die Planung startet Docker nicht.",
    copyPlan:"Planbefehl kopieren",
    alternate:"Alternative: offizieller Mac-Befehl mit festgelegter Version",
    localWizard:"Öffnen Sie die vollständige URL „Private local wizard“ aus dem Terminal auf demselben Computer. Lassen Sie das Terminal offen und geben Sie die URL nicht weiter.",
    startTitle:"4. Prüfen und mit der Entwicklung beginnen",
    verifyRoute:"Öffnen Sie NextDeveloper unten und melden Sie sich im konfigurierten NextID-Realm mit einem für die Organisation berechtigten Konto an.",
    verifyDeps:"Prüfen Sie Module und Abhängigkeiten lokal. Eine erreichbare Seite oder ein grüner Container belegt nicht, dass NextProject, NextAI oder NextShield funktionieren.",
    workflow:"Wählen Sie ein berechtigtes Projekt oder erstellen Sie eines mit passender Rolle. Beginnen Sie mit der Analyse. Prüfen Sie vor der Veröffentlichung auf GitHub exakt die lokal getestete Revision.",
    open:"NextDeveloper auf diesem Computer öffnen",
    workspace:"Lokalen Arbeitsbereich öffnen",
    empty:"Wenn kein Projekt erscheint oder ein Modul fehlt, prüfen Sie das berechtigte Profil. Diese Seite erstellt keine Projekte, Konten oder Rollen und schaltet keine Veröffentlichung frei.",
    source:"NextDeveloper-Quellcode",
    roadmap:"NextDeveloper-Analyse",
    none:"Keine zusätzlichen Abhängigkeiten.",
    selected:"Ausgewählte Zielmodule",
    select:"Wählen Sie mindestens ein Zielmodul.",
    unverified:"Dies ist ein Abhängigkeitsplan. Der offizielle Assistent installiert das freigegebene Profil, nicht das gewählte Modulpaket. Fehlende oder ungeprüfte Module bleiben gesperrt.",
    mac:"Nutzen Sie das Terminal dieses Macs bei laufendem Docker Desktop.",
    windows:"Nutzen Sie den offiziellen NextSetup-Windows-Starter mit Docker Desktop und WSL2. Der Mac-Befehl ist hier nicht verfügbar.",
    linux:"Nutzen Sie die offizielle Linux-Anleitung. Eine Desktop-Installation unter Linux ist für diese Umgebung hier nicht geprüft.",
    hidden:"Bestätigen Sie, dass Sie den Assistenten prüfen und selbst starten. Dann erscheint der Mac-Befehl.",
    ready:"Die offizielle Version wird vor dem Start geprüft. Installiert wird das Kernsystem oder Profil, nicht automatisch das gewählte Modulpaket.",
    notMac:"Nutzen Sie die offiziellen Hinweise für Ihre Plattform. Hier wird kein anderer Befehl erzeugt.",
    copied:"Befehl kopiert.",
    manual:"Zwischenablage nicht verfügbar. Kopieren Sie den Befehl manuell.",
  };
  locale["ar"] = {
    pageTitle:"NextDeveloper · إعداد سطح المكتب",
    desktop:"سطح المكتب",
    stepsLabel:"خطوات الإعداد",
    catalogLoading:"جارٍ تحميل دليل الوحدات…",
    catalogUnavailable:"تعذّر تحميل دليل الوحدات. حدّث الصفحة أو استخدم دليل NextSetup الرسمي.",
    language:"اللغة",
    title:"إعداد بيئة التطوير",
    intro:"اختر وحدة أو أكثر وراجع البيئة الافتراضية وتبعياتها قبل تشغيل برنامج التثبيت المعتمد.",
    boundary:"لا يمكن لهذه الصفحة تشغيل Docker أو تسجيل دخولك أو تثبيت الحزم أو قراءة جهازك. نفّذ الأمر المعتمد بنفسك في الطرفية. لا تُدخل كلمات المرور أو روابط المعالج الخاص.",
    chooseTitle:"1. اختر الوحدات التي تريد تطويرها",
    chooseHelp:"يثبّت ملف تعريف NextSetup المعتمد الوحدات الافتراضية، ولا يمكن إلغاء تحديدها.",
    target:"الوحدات المستهدفة",
    base:"البيئة الافتراضية · ثابتة",
    required:"مساحة عمل التطوير · مطلوبة",
    extra:"التبعيات الإضافية · بما فيها غير المباشرة",
    prepareTitle:"2. تحقّق من جهازك",
    platform:"نظام التشغيل",
    installTitle:"3. التثبيت من الطرفية",
    installHelp:"راجع الخطة أولًا. شغّل المعالج، واختر ملف تعريف مصرحًا به، ثم وافق على التثبيت في المعالج المحلي الخاص. لا تُعد تثبيت ملف تعريف عامل بسبب وحدة مفقودة.",
    official:"افتح برنامج تثبيت NextSetup الرسمي",
    release:"إصدار سطح المكتب المحدد",
    confirm:"سأراجع ملف التعريف المحلي وأنفّذ الأمر بنفسي.",
    coreCommand:"مخطط سطح المكتب · تشغيل النظام الأساسي أو ملف التعريف المعتمد",
    copy:"انسخ أمر التشغيل",
    desktopFiles:"ملفات مخطط سطح المكتب",
    downloadsHelp:"نزّل الملفين إلى المجلد نفسه. افتح الطرفية فيه وانسخ أمر التخطيط. لا تُشغّل الخطة Docker.",
    copyPlan:"انسخ أمر التخطيط",
    alternate:"بديل: الأمر الرسمي لإصدار Mac المحدد",
    localWizard:"افتح رابط «Private local wizard» الكامل الذي تعرضه الطرفية على الجهاز نفسه. اترك الطرفية مفتوحة ولا تشارك الرابط.",
    startTitle:"4. تحقّق وابدأ التطوير",
    verifyRoute:"افتح NextDeveloper من الرابط أدناه وسجّل الدخول عبر نطاق NextID المُعدّ بحساب مصرح له لدى المؤسسة المحددة.",
    verifyDeps:"تحقّق محليًا من الوحدات وتبعياتها. فتح الصفحة أو ظهور حاوية خضراء لا يثبت عمل NextProject أو NextAI أو NextShield.",
    workflow:"اختر مشروعًا مصرحًا به أو أنشئ مشروعًا إذا كان دورك يسمح بذلك. ابدأ التحليل في NextDeveloper وراجع النسخة التي اختُبرت محليًا قبل النشر على GitHub.",
    open:"افتح NextDeveloper على هذا الجهاز",
    workspace:"افتح مساحة العمل المحلية",
    empty:"إذا لم يظهر مشروع أو تعذّر استخدام وحدة، فتحقّق من ملف التعريف المصرح به. لا تُنشئ هذه الصفحة مشاريع أو حسابات أو أدوارًا ولا تُفعّل النشر.",
    source:"الشيفرة المصدرية لـ NextDeveloper",
    roadmap:"تحليل NextDeveloper",
    none:"لا توجد تبعيات إضافية.",
    selected:"الوحدات المستهدفة المحددة",
    select:"اختر وحدة مستهدفة واحدة على الأقل.",
    unverified:"هذه خطة للتبعيات. يثبّت المعالج الرسمي ملف التعريف المعتمد، لا حزمة الوحدات المحددة. تظل الوحدات المفقودة أو غير المتحقَّق منها محظورة.",
    mac:"استخدم الطرفية على جهاز Mac هذا مع تشغيل Docker Desktop المحلي.",
    windows:"استخدم مشغّل NextSetup الرسمي لنظام Windows مع تكامل Docker Desktop وWSL2. أمر Mac غير متاح هنا.",
    linux:"استخدم دليل NextSetup الرسمي لنظام Linux. لا توفّر هذه الصفحة تثبيتًا متحقَّقًا منه للبيئة المحددة على سطح مكتب Linux.",
    hidden:"أكّد أنك ستراجع المعالج وتشغّله بنفسك ليظهر أمر Mac.",
    ready:"يُتحقَّق من الإصدار الرسمي قبل التشغيل. هذا مثبت للنظام الأساسي أو ملف التعريف، وليس تثبيتًا آليًا للوحدات المحددة.",
    notMac:"استخدم الإرشادات الرسمية المناسبة لنظامك أعلاه. لا يُنشأ هنا أمر بديل.",
    copied:"تم نسخ الأمر.",
    manual:"الحافظة غير متاحة. حدّد الأمر وانسخه يدويًا.",
  };
  locale["ku"] = {
    pageTitle:"NextDeveloper · Sazkirina sermaseyê",
    desktop:"Sermase",
    stepsLabel:"Gavên sazkirinê",
    catalogLoading:"Kataloga modulan tê barkirin…",
    catalogUnavailable:"Kataloga modulan bar nebû. Rûpelê nû bikin an rêbera fermî ya NextSetup bikar bînin.",
    language:"Ziman",
    title:"Jîngeha pêşxistinê saz bikin",
    intro:"Modulek an çend modulan hilbijêrin. Berî xebitandina sazkerê pejirandî, jîngeha bingehîn û girêdayiyan kontrol bikin.",
    boundary:"Ev rûpel nikare Docker bixebitîne, we têxe hesabê, pakêtan saz bike an komputera we bixwîne. Fermanê di Termînalê de bi xwe bixebitînin. Şîfre û lînkên taybet li vir nenivîsin.",
    chooseTitle:"1. Modulên ku hûn ê pêş bixin hilbijêrin",
    chooseHelp:"Profîla pejirandî ya NextSetup modulên bingehîn saz dike. Hûn nikarin hilbijartina wan rakin.",
    target:"Modulên hedef",
    base:"Jîngeha bingehîn · sabît",
    required:"Qada xebata pêşxistinê · pêwîst",
    extra:"Girêdayiyên zêde · bi yên nerasterast re",
    prepareTitle:"2. Komputera xwe kontrol bikin",
    platform:"Pergala xebitandinê",
    installTitle:"3. Di Termînalê de saz bikin",
    installHelp:"Pêşî planê bixwînin. Rêberê sazkerê vekin, profîleke destûrdar hilbijêrin û di rêbera herêmî ya taybet de sazkirinê bipejirînin. Ji ber moduleke kêm profîla heyî ji nû ve saz nekin.",
    official:"Sazkerê fermî yê NextSetup vekin",
    release:"Guhertoya sabît a sermaseyê",
    confirm:"Ez ê profîla herêmî kontrol bikim û fermanê bi xwe bixebitînim.",
    coreCommand:"Plansazê sermaseyê · bingeh an profîla pejirandî dest pê bike",
    copy:"Fermana destpêkirinê kopî bikin",
    desktopFiles:"Pelên plansazê sermaseyê",
    downloadsHelp:"Her du pelan daxînin heman peldankê. Termînalê li wir vekin û fermana planê kopî bikin. Plan Docker nade xebitandin.",
    copyPlan:"Fermana planê kopî bikin",
    alternate:"Alternatîf: fermana fermî ya guhertoya sabît a Mac",
    localWizard:"Lînka tam a «Private local wizard» ku di Termînalê de xuya dike li ser heman komputerê vekin. Termînalê vekirî bihêlin û lînkê parve nekin.",
    startTitle:"4. Kontrol bikin û dest bi pêşxistinê bikin",
    verifyRoute:"Bi lînka li jêr NextDeveloper vekin û bi hesabeke destûrdar a saziya hilbijartî, ji rêya qada mîhengkirî ya NextID ve têkevin.",
    verifyDeps:"Modulên hilbijartî û girêdayiyên wan li jîngeha herêmî kontrol bikin. Rûpeleke vekirî an konteynireke kesk bi tena xwe nîşan nade ku NextProject, NextAI an NextShield dixebitin.",
    workflow:"Projeyeke destûrdar hilbijêrin an heke rola we destûr dide projeyekê biafirînin. Di NextDeveloper de bi Analîzê dest pê bikin. Berî weşana li GitHub guhertoya herêmî ya ceribandî kontrol bikin.",
    open:"NextDeveloper li ser vê komputerê vekin",
    workspace:"Qada xebata herêmî vekin",
    empty:"Heke proje xuya nabe an modulek tune ye, profîla destûrdar kontrol bikin. Ev rûpel proje, hesab an rol nafirîne û weşanê çalak nake.",
    source:"Koda çavkanî ya NextDeveloper",
    roadmap:"Analîza NextDeveloper",
    none:"Girêdayiyeke zêde tune ye.",
    selected:"Modulên hedef ên hilbijartî",
    select:"Herî kêm moduleke hedef hilbijêrin.",
    unverified:"Ev plana girêdayiyan e. Sazkerê fermî profîla pejirandî saz dike, ne pakêta hilbijartî. Modulên kêm an nehatine kontrolkirin girtî dimînin.",
    mac:"Termînalê li ser vê Macê bikar bînin û Docker Desktop vekirî bihêlin.",
    windows:"Destpêkera fermî ya NextSetup ji bo Windows bi Docker Desktop û WSL2 bikar bînin. Fermana Mac li vir tune ye.",
    linux:"Rêbera fermî ya NextSetup ji bo Linux bikar bînin. Sazkirina sermaseya Linux ji bo vê jîngehê li vir nehatiye piştrastkirin.",
    hidden:"Piştrast bikin ku hûn ê rêberê bi xwe kontrol bikin û bixebitînin da fermana Mac xuya bibe.",
    ready:"Guhertoya fermî berî destpêkirinê tê kontrolkirin. Ev sazkerê bingeh an profîlê ye; modulên hilbijartî bixweber saz nake.",
    notMac:"Rêbera fermî ya pergala xwe li jor bikar bînin. Li vir fermaneke din nayê çêkirin.",
    copied:"Ferman hat kopîkirin.",
    manual:"Panoya kopîkirinê nayê bikaranîn. Fermanê bi dest hilbijêrin û kopî bikin.",
  };
  locale["es"] = {
    pageTitle:"NextDeveloper · Configuración de escritorio",
    desktop:"Escritorio",
    stepsLabel:"Pasos de configuración",
    catalogLoading:"Cargando el catálogo de módulos…",
    catalogUnavailable:"No se pudo cargar el catálogo. Actualice la página o consulte la guía oficial de NextSetup.",
    language:"Idioma",
    title:"Configure su entorno de desarrollo",
    intro:"Elija uno o varios módulos. Revise el entorno predeterminado y todas las dependencias antes de ejecutar el instalador aprobado.",
    boundary:"Esta página no puede ejecutar Docker, iniciar sesión por usted, instalar paquetes ni leer su equipo. Ejecute el comando aprobado en la terminal. No introduzca contraseñas ni enlaces privados del asistente.",
    chooseTitle:"1. Elija los módulos que va a desarrollar",
    chooseHelp:"El perfil aprobado de NextSetup instala los módulos predeterminados. No se pueden desmarcar.",
    target:"Módulos de destino",
    base:"Entorno predeterminado · fijo",
    required:"Espacio de desarrollo · obligatorio",
    extra:"Dependencias adicionales · incluidas las indirectas",
    prepareTitle:"2. Compruebe su equipo",
    platform:"Sistema operativo",
    installTitle:"3. Instale desde la terminal",
    installHelp:"Revise primero el plan. Abra el instalador, elija un perfil autorizado y apruebe la instalación en el asistente local privado. No reinstale un perfil en funcionamiento por un módulo que falte.",
    official:"Abrir el instalador oficial de NextSetup",
    release:"Versión de escritorio fijada",
    confirm:"Revisaré el perfil local y ejecutaré el comando personalmente.",
    coreCommand:"Planificador de escritorio · iniciar el núcleo o perfil aprobado",
    copy:"Copiar comando de inicio",
    desktopFiles:"Archivos del planificador de escritorio",
    downloadsHelp:"Descargue ambos archivos en la misma carpeta. Abra allí la terminal y copie el comando del plan. El plan no inicia Docker.",
    copyPlan:"Copiar comando del plan",
    alternate:"Alternativa: comando oficial para la versión fijada de Mac",
    localWizard:"Abra en este mismo equipo la URL completa «Private local wizard» que aparece en la terminal. Mantenga la terminal abierta y no comparta la URL.",
    startTitle:"4. Verifique y empiece a desarrollar",
    verifyRoute:"Abra NextDeveloper con el enlace inferior e inicie sesión en el dominio de NextID configurado con una cuenta autorizada para la institución.",
    verifyDeps:"Verifique localmente los módulos y sus dependencias. Una página accesible o un contenedor en verde no demuestran que funcionen NextProject, NextAI o NextShield.",
    workflow:"Seleccione un proyecto autorizado o cree uno si su rol se lo permite. Empiece por Análisis en NextDeveloper y revise la versión exacta probada localmente antes de publicar en GitHub.",
    open:"Abrir NextDeveloper en este equipo",
    workspace:"Abrir el espacio de trabajo local",
    empty:"Si no aparece un proyecto o falta un módulo, compruebe el perfil autorizado. Esta página no crea proyectos, cuentas ni roles ni habilita la publicación.",
    source:"Código fuente de NextDeveloper",
    roadmap:"Análisis de NextDeveloper",
    none:"No hay dependencias adicionales.",
    selected:"Módulos de destino seleccionados",
    select:"Elija al menos un módulo de destino.",
    unverified:"Este es un plan de dependencias. El asistente oficial instala el perfil aprobado, no el conjunto de módulos elegido. Los módulos ausentes o no verificados quedan bloqueados.",
    mac:"Use la terminal de este Mac con Docker Desktop abierto.",
    windows:"Use el iniciador oficial de NextSetup para Windows con Docker Desktop y WSL2. El comando de Mac no está disponible aquí.",
    linux:"Use la guía oficial de NextSetup para Linux. Esta página no ofrece una instalación de escritorio verificada en Linux para ese entorno.",
    hidden:"Confirme que revisará el instalador y lo ejecutará personalmente para ver el comando de Mac.",
    ready:"La versión oficial se comprueba antes de arrancar. Este instalador inicia el núcleo o perfil, no instala automáticamente los módulos seleccionados.",
    notMac:"Use las instrucciones oficiales de su plataforma indicadas arriba. Aquí no se genera un comando alternativo.",
    copied:"Comando copiado.",
    manual:"Portapapeles no disponible. Seleccione y copie el comando manualmente.",
  };
  locale["ja"] = {
    pageTitle:"NextDeveloper · デスクトップのセットアップ",
    desktop:"デスクトップ",
    stepsLabel:"セットアップ手順",
    catalogLoading:"モジュールカタログを読み込んでいます…",
    catalogUnavailable:"モジュールカタログを読み込めません。ページを更新するか、NextSetup の公式ガイドを利用してください。",
    language:"言語",
    title:"開発環境をセットアップする",
    intro:"モジュールを選び、承認済みインストーラーを実行する前に基本環境と追加の依存関係を確認します。",
    boundary:"このページは Docker の起動、ログイン、パッケージのインストール、端末の読み取りを行いません。承認済みのコマンドはターミナルでご自身で実行してください。パスワードや非公開のウィザードリンクを入力しないでください。",
    chooseTitle:"1. 開発するモジュールを選ぶ",
    chooseHelp:"承認済みの NextSetup プロファイルが基本モジュールをインストールします。選択は解除できません。",
    target:"対象モジュール",
    base:"基本環境 · 固定",
    required:"開発ワークスペース · 必須",
    extra:"追加の依存関係 · 間接依存を含む",
    prepareTitle:"2. デスクトップ環境を確認する",
    platform:"オペレーティングシステム",
    installTitle:"3. ターミナルでインストールする",
    installHelp:"先に計画を確認します。この端末でガイドを起動し、許可されたプロファイルを選んで非公開のローカルウィザードからインストールを承認します。不足するモジュールのために既存プロファイルを再インストールしないでください。",
    official:"公式 NextSetup インストーラーを開く",
    release:"固定されたデスクトップ版",
    confirm:"ローカルプロファイルを確認し、自分でコマンドを実行します。",
    coreCommand:"デスクトッププランナー · 承認済みの基本環境を起動",
    copy:"起動コマンドをコピー",
    desktopFiles:"デスクトッププランナーのファイル",
    downloadsHelp:"両方のファイルを同じフォルダーに保存します。そこでターミナルを開き、計画コマンドをコピーします。計画の表示では Docker は起動しません。",
    copyPlan:"計画コマンドをコピー",
    alternate:"代替方法：固定版の公式 Mac コマンド",
    localWizard:"ターミナルに表示された「Private local wizard」の完全な URL を同じ端末で開きます。ターミナルは開いたままにし、URL を共有しないでください。",
    startTitle:"4. 確認して開発を始める",
    verifyRoute:"下のリンクから NextDeveloper を開き、選んだ組織で既に許可されているアカウントを使い、設定済みの NextID レルムでログインします。",
    verifyDeps:"選んだモジュールと依存関係をローカルで確認します。ページの表示やコンテナの緑色だけでは、NextProject、NextAI、NextShield の動作は確認できません。",
    workflow:"許可されたプロジェクトを選ぶか、権限があれば作成します。NextDeveloper の分析から開始し、GitHub に公開する前にローカルでテストした正確なリビジョンを確認します。",
    open:"この端末で NextDeveloper を開く",
    workspace:"ローカルワークスペースを開く",
    empty:"プロジェクトやモジュールが表示されない場合は許可されたプロファイルを確認してください。このページは実際のプロジェクト、アカウント、ロールを作成せず、公開も有効にしません。",
    source:"NextDeveloper のソース",
    roadmap:"NextDeveloper の分析",
    none:"追加の依存関係はありません。",
    selected:"選択した対象",
    select:"対象を一つ以上選択してください。",
    unverified:"これは依存関係の計画です。公式ランチャーが導入するのは承認されたプロファイルで、選択したモジュール一式ではありません。未導入・未検証のモジュールは利用できません。",
    mac:"この Mac で Docker Desktop を起動し、ターミナルを使ってください。",
    windows:"Docker Desktop と WSL2 の連携を有効にし、公式 NextSetup Windows ランチャーを使用してください。ここでは Mac 用コマンドは提供しません。",
    linux:"公式 NextSetup Linux ガイドを利用してください。この環境に対する検証済み Linux デスクトップインストールは提供していません。",
    hidden:"インストーラーを確認して自分で実行することを承認すると、Mac コマンドが表示されます。",
    ready:"公式バージョンを起動前に確認します。基本環境またはプロファイルをインストールし、選んだモジュールを自動でインストールするものではありません。",
    notMac:"上記のプラットフォーム別公式手順を使用してください。ここでは別のコマンドは生成されません。",
    copied:"コマンドをコピーしました。",
    manual:"クリップボードを利用できません。コマンドを選択して手動でコピーしてください。",
  };
  locale["zh-CN"] = {
    pageTitle:"NextDeveloper · 桌面设置",
    desktop:"桌面",
    stepsLabel:"设置步骤",
    catalogLoading:"正在加载模块目录…",
    catalogUnavailable:"无法加载模块目录。请刷新页面或使用 NextSetup 官方指南。",
    language:"语言",
    title:"设置开发环境",
    intro:"选择一个或多个模块，在运行获准的安装程序之前，检查默认环境及附加依赖项。",
    boundary:"本页面不能运行 Docker、替您登录、安装软件包或读取您的电脑。请自行在终端运行获准的命令。请勿在此输入密码或私密向导链接。",
    chooseTitle:"1. 选择要开发的模块",
    chooseHelp:"获准的 NextSetup 配置会安装默认模块。默认模块不可取消选择。",
    target:"目标模块",
    base:"默认环境 · 固定",
    required:"开发工作区 · 必需",
    extra:"附加依赖项 · 包含间接依赖",
    prepareTitle:"2. 检查您的电脑",
    platform:"操作系统",
    installTitle:"3. 在终端安装",
    installHelp:"请先查看计划。在本机打开向导、选择有权使用的配置，然后在私密本地向导中批准安装。请勿因缺少模块而重装已运行的配置。",
    official:"打开 NextSetup 官方安装程序",
    release:"已锁定的桌面版本",
    confirm:"我将检查本地配置并亲自在终端运行命令。",
    coreCommand:"桌面计划工具 · 启动获准的核心环境或配置",
    copy:"复制启动命令",
    desktopFiles:"桌面计划工具文件",
    downloadsHelp:"将两个文件下载到同一文件夹，在该文件夹打开终端并复制计划命令。查看计划不会启动 Docker。",
    copyPlan:"复制计划命令",
    alternate:"备选：指定版本的 Mac 官方命令",
    localWizard:"在同一台电脑上打开终端中显示的完整「Private local wizard」链接。保持终端开启，不要分享该链接。",
    startTitle:"4. 验证并开始开发",
    verifyRoute:"通过下方链接打开 NextDeveloper，使用已获所选机构授权的账号，通过已配置的 NextID 域登录。",
    verifyDeps:"在本地确认所选模块及其依赖。页面能打开或容器显示绿色，并不能证明 NextProject、NextAI 或 NextShield 的功能正常。",
    workflow:"选择获准的项目，或在角色允许时创建项目。在 NextDeveloper 中从分析开始，并在发布到 GitHub 之前审核本地实际测试的确切修订版本。",
    open:"在本机打开 NextDeveloper",
    workspace:"打开本地工作区",
    empty:"如果找不到项目或模块不可用，请检查有权使用的配置。本页面不会创建实际项目、账号或角色，也不会启用发布。",
    source:"NextDeveloper 源代码",
    roadmap:"NextDeveloper 分析",
    none:"没有附加依赖项。",
    selected:"已选目标模块",
    select:"请选择至少一个目标模块。",
    unverified:"这是一份依赖计划。官方启动器安装获准的配置，不安装所选模块组合。缺失或未经验证的模块仍不可用。",
    mac:"请先打开本机的 Docker Desktop，再使用 Mac 终端。",
    windows:"请使用 NextSetup 官方 Windows 启动器，并启用 Docker Desktop 的 WSL2 集成。这里不提供 Mac 命令。",
    linux:"请使用 NextSetup 官方 Linux 指南。本页面未提供所选环境经过验证的 Linux 桌面安装方式。",
    hidden:"确认您会先检查安装程序并亲自运行，随后显示 Mac 命令。",
    ready:"启动前会核验指定的官方版本。该安装程序用于核心环境或配置，不会自动安装所选模块。",
    notMac:"请使用上方与操作系统对应的官方指南。这里不会生成其他命令。",
    copied:"已复制命令。",
    manual:"剪贴板不可用。请选择命令并手动复制。",
  };
  locale["fr"] = {
    pageTitle:"NextDeveloper · Configuration du poste de travail",
    desktop:"Poste de travail",
    stepsLabel:"Étapes de configuration",
    catalogLoading:"Chargement du catalogue des modules…",
    catalogUnavailable:"Impossible de charger le catalogue. Actualisez la page ou utilisez le guide officiel de NextSetup.",
    language:"Langue",
    title:"Configurer votre environnement de développement",
    intro:"Choisissez les modules et vérifiez l’environnement par défaut ainsi que leurs dépendances avant d’exécuter le programme d’installation approuvé.",
    boundary:"Cette page ne peut pas lancer Docker, vous connecter, installer des paquets ou lire votre ordinateur. Exécutez vous-même la commande approuvée dans le terminal. Ne saisissez ici ni mot de passe ni lien privé de l’assistant.",
    chooseTitle:"1. Choisir les modules à développer",
    chooseHelp:"Le profil NextSetup approuvé installe les modules par défaut. Ils ne peuvent pas être désélectionnés.",
    target:"Modules cibles",
    base:"Environnement par défaut · fixe",
    required:"Espace de développement · obligatoire",
    extra:"Dépendances supplémentaires · y compris les dépendances indirectes",
    prepareTitle:"2. Vérifier votre poste",
    platform:"Système d’exploitation",
    installTitle:"3. Installer depuis le terminal",
    installHelp:"Examinez d’abord le plan. Ouvrez l’assistant, choisissez un profil autorisé et approuvez l’installation dans l’assistant local privé. Ne réinstallez pas un profil fonctionnel à cause d’un module manquant.",
    official:"Ouvrir le programme d’installation officiel de NextSetup",
    release:"Version de bureau fixée",
    confirm:"Je vérifierai le profil local et j’exécuterai moi-même la commande.",
    coreCommand:"Planificateur de bureau · lancer le socle ou le profil approuvé",
    copy:"Copier la commande de lancement",
    desktopFiles:"Fichiers du planificateur de bureau",
    downloadsHelp:"Téléchargez les deux fichiers dans le même dossier. Ouvrez-y le terminal et copiez la commande de planification. Le plan ne démarre pas Docker.",
    copyPlan:"Copier la commande de planification",
    alternate:"Autre option : commande Mac de la version officielle fixée",
    localWizard:"Ouvrez sur ce même ordinateur l’URL complète « Private local wizard » affichée dans le terminal. Laissez le terminal ouvert et ne partagez pas l’URL.",
    startTitle:"4. Vérifier et commencer le développement",
    verifyRoute:"Ouvrez NextDeveloper ci-dessous et connectez-vous au domaine NextID configuré avec un compte déjà autorisé par l’organisation.",
    verifyDeps:"Vérifiez les modules et leurs dépendances localement. Une page accessible ou un conteneur vert ne prouve pas que NextProject, NextAI ou NextShield fonctionnent.",
    workflow:"Choisissez un projet autorisé ou créez-en un si votre rôle le permet. Commencez par l’analyse dans NextDeveloper et vérifiez la révision exacte testée localement avant de publier sur GitHub.",
    open:"Ouvrir NextDeveloper sur cet ordinateur",
    workspace:"Ouvrir l’espace de travail local",
    empty:"Si un projet n’apparaît pas ou si un module est indisponible, vérifiez le profil autorisé. Cette page ne crée ni projets, ni comptes, ni rôles et n’active jamais la publication.",
    source:"Code source de NextDeveloper",
    roadmap:"Analyse de NextDeveloper",
    none:"Aucune dépendance supplémentaire.",
    selected:"Modules cibles sélectionnés",
    select:"Sélectionnez au moins un module cible.",
    unverified:"Il s’agit d’un plan de dépendances. L’assistant officiel installe le profil approuvé, pas le lot de modules sélectionné. Les modules absents ou non vérifiés restent bloqués.",
    mac:"Utilisez le terminal de ce Mac avec Docker Desktop ouvert.",
    windows:"Utilisez le lanceur Windows officiel de NextSetup avec l’intégration WSL2 de Docker Desktop. La commande Mac n’est pas disponible ici.",
    linux:"Utilisez le guide officiel NextSetup pour Linux. Cette page ne fournit pas d’installation de bureau Linux vérifiée pour cet environnement.",
    hidden:"Confirmez que vous examinerez l’assistant et le lancerez vous-même pour afficher la commande Mac.",
    ready:"La version officielle est vérifiée avant le lancement. Cet installateur configure le socle ou le profil, pas automatiquement les modules sélectionnés.",
    notMac:"Utilisez les instructions officielles de votre système ci-dessus. Aucune autre commande n’est générée ici.",
    copied:"Commande copiée.",
    manual:"Presse-papiers indisponible. Sélectionnez et copiez la commande manuellement.",
  };
  locale["ru"] = {
    pageTitle:"NextDeveloper · Настройка рабочего компьютера",
    desktop:"Рабочий компьютер",
    stepsLabel:"Шаги настройки",
    catalogLoading:"Загрузка каталога модулей…",
    catalogUnavailable:"Не удалось загрузить каталог. Обновите страницу или воспользуйтесь официальным руководством NextSetup.",
    language:"Язык",
    title:"Настройте среду разработки",
    intro:"Выберите модули и проверьте среду по умолчанию и зависимости перед запуском утверждённой программы установки.",
    boundary:"Эта страница не может запустить Docker, войти за вас, установить пакеты или прочитать данные с вашего компьютера. Выполните утверждённую команду в терминале самостоятельно. Не вводите здесь пароли или закрытые ссылки мастера.",
    chooseTitle:"1. Выберите модули для разработки",
    chooseHelp:"Утверждённый профиль NextSetup устанавливает модули по умолчанию. Снять их выбор нельзя.",
    target:"Целевые модули",
    base:"Среда по умолчанию · фиксирована",
    required:"Рабочая область разработки · обязательна",
    extra:"Дополнительные зависимости · включая косвенные",
    prepareTitle:"2. Проверьте рабочий компьютер",
    platform:"Операционная система",
    installTitle:"3. Установите через терминал",
    installHelp:"Сначала проверьте план. Откройте мастер, выберите разрешённый профиль и подтвердите установку в закрытом локальном мастере. Не переустанавливайте работающий профиль из-за отсутствующего модуля.",
    official:"Открыть официальный установщик NextSetup",
    release:"Зафиксированная версия для рабочего компьютера",
    confirm:"Я проверю локальный профиль и выполню команду самостоятельно.",
    coreCommand:"Планировщик · запустить утверждённую базовую среду или профиль",
    copy:"Скопировать команду запуска",
    desktopFiles:"Файлы планировщика",
    downloadsHelp:"Загрузите оба файла в одну папку. Откройте терминал в этой папке и скопируйте команду планирования. Планирование не запускает Docker.",
    copyPlan:"Скопировать команду планирования",
    alternate:"Альтернатива: команда зафиксированной официальной версии для Mac",
    localWizard:"Откройте полный адрес «Private local wizard», показанный в терминале, на том же компьютере. Не закрывайте терминал и не передавайте ссылку другим.",
    startTitle:"4. Проверьте и начните разработку",
    verifyRoute:"Откройте NextDeveloper по ссылке ниже и войдите через настроенный домен NextID с учётной записью, уже допущенной к работе в выбранной организации.",
    verifyDeps:"Проверьте модули и зависимости локально. Доступная страница или зелёный контейнер сами по себе не доказывают, что NextProject, NextAI или NextShield работают.",
    workflow:"Выберите разрешённый проект или создайте новый, если это допускает ваша роль. Начните с анализа в NextDeveloper. Перед публикацией на GitHub проверьте точную версию, протестированную локально.",
    open:"Открыть NextDeveloper на этом компьютере",
    workspace:"Открыть локальную рабочую область",
    empty:"Если проект не виден или модуль недоступен, проверьте разрешённый профиль. Эта страница не создаёт проекты, учётные записи или роли и не разрешает публикацию.",
    source:"Исходный код NextDeveloper",
    roadmap:"Анализ NextDeveloper",
    none:"Дополнительных зависимостей нет.",
    selected:"Выбранные целевые модули",
    select:"Выберите хотя бы один целевой модуль.",
    unverified:"Это план зависимостей. Официальный мастер устанавливает утверждённый профиль, а не выбранный набор модулей. Отсутствующие или непроверенные модули остаются недоступными.",
    mac:"Используйте терминал этого Mac при запущенном Docker Desktop.",
    windows:"Используйте официальный запуск NextSetup для Windows с интеграцией Docker Desktop и WSL2. Команда для Mac здесь недоступна.",
    linux:"Воспользуйтесь официальным руководством NextSetup для Linux. Для этой среды здесь нет проверенной установки на рабочий компьютер с Linux.",
    hidden:"Подтвердите, что проверите мастер и запустите его сами, чтобы увидеть команду для Mac.",
    ready:"Официальная версия проверяется перед запуском. Этот установщик настраивает базовую среду или профиль и не устанавливает автоматически выбранные модули.",
    notMac:"Используйте официальные инструкции для вашей системы выше. Здесь не создаются другие команды.",
    copied:"Команда скопирована.",
    manual:"Буфер обмена недоступен. Выделите и скопируйте команду вручную.",
  };
  for (const [id, extras] of Object.entries({
  "en": {
    "findModules": "Find a module",
    "noMatch": "No matching modules.",
    "newModule": "New module",
    "newModuleName": "New module code",
    "newModuleHelp": "Use next followed by 2–32 ASCII letters or digits (example: nextsample). This only adds a planning intent; it creates no repository and installs nothing.",
    "newModuleInvalid": "Enter a valid, unused module code.",
    "dependencyPending": "Dependency verification pending",
    "intent": "Planning intent"
  },
  "tr": {
    "findModules": "Modül bul",
    "noMatch": "Eşleşen modül yok.",
    "newModule": "Yeni modül",
    "newModuleName": "Yeni modül kodu",
    "newModuleHelp": "next ile başlayıp 2–32 ASCII harf veya rakam kullanın (örnek: nextsample). Bu yalnız planlama niyetidir; depo oluşturmaz veya kurulum yapmaz.",
    "newModuleInvalid": "Geçerli ve kullanılmayan bir modül kodu girin.",
    "dependencyPending": "Bağımlılık doğrulaması bekliyor",
    "intent": "Planlama niyeti"
  },
  "de": {
    "findModules": "Modul suchen",
    "noMatch": "Keine passenden Module.",
    "newModule": "Neues Modul",
    "newModuleName": "Code des neuen Moduls",
    "newModuleHelp": "Verwenden Sie next gefolgt von 2–32 ASCII-Buchstaben oder Ziffern (z. B. nextsample). Dies ist nur eine Planung; es wird kein Repository erstellt und nichts installiert.",
    "newModuleInvalid": "Geben Sie einen gültigen, unbenutzten Modulcode ein.",
    "dependencyPending": "Abhängigkeiten noch nicht geprüft",
    "intent": "Planungsvorhaben"
  },
  "ar": {
    "findModules": "ابحث عن وحدة",
    "noMatch": "لا توجد وحدات مطابقة.",
    "newModule": "وحدة جديدة",
    "newModuleName": "رمز الوحدة الجديدة",
    "newModuleHelp": "استخدم next متبوعةً بـ 2–32 حرفًا أو رقمًا من ASCII، مثل nextsample. هذا للتخطيط فقط ولا ينشئ مستودعًا أو يثبّت شيئًا.",
    "newModuleInvalid": "أدخل رمز وحدة صالحًا وغير مستخدم.",
    "dependencyPending": "التحقّق من التبعيات قيد الانتظار",
    "intent": "نية التخطيط"
  },
  "ku": {
    "findModules": "Li modulekê bigerin",
    "noMatch": "Moduleke lihevhatî tune ye.",
    "newModule": "Modula nû",
    "newModuleName": "Koda modula nû",
    "newModuleHelp": "Bi next dest pê bikin û 2–32 tîp an hejmarên ASCII bi kar bînin (mînak: nextsample). Ev tenê niyeta planê ye; depoyê nafirîne û tiştek saz nake.",
    "newModuleInvalid": "Koda moduleke derbasdar û nehatiye bikaranîn binivîsin.",
    "dependencyPending": "Piştrastkirina girêdayiyan li bendê ye",
    "intent": "Niyeta plansaziyê"
  },
  "es": {
    "findModules": "Buscar un módulo",
    "noMatch": "No hay módulos coincidentes.",
    "newModule": "Módulo nuevo",
    "newModuleName": "Código del nuevo módulo",
    "newModuleHelp": "Use next seguido de 2–32 letras o dígitos ASCII, por ejemplo nextsample. Solo se añade una intención de planificación; no se crea un repositorio ni se instala nada.",
    "newModuleInvalid": "Introduzca un código de módulo válido y sin usar.",
    "dependencyPending": "Verificación de dependencias pendiente",
    "intent": "Intención de planificación"
  },
  "ja": {
    "findModules": "モジュールを検索",
    "noMatch": "一致するモジュールがありません。",
    "newModule": "新規モジュール",
    "newModuleName": "新規モジュールコード",
    "newModuleHelp": "next の後に ASCII 英数字を 2～32 文字入力します（例：nextsample）。計画に追加するだけで、リポジトリの作成やインストールは行いません。",
    "newModuleInvalid": "有効で未使用のモジュールコードを入力してください。",
    "dependencyPending": "依存関係の確認待ち",
    "intent": "計画への追加"
  },
  "zh-CN": {
    "findModules": "查找模块",
    "noMatch": "没有匹配的模块。",
    "newModule": "新模块",
    "newModuleName": "新模块代码",
    "newModuleHelp": "以 next 开头，后接 2–32 个 ASCII 字母或数字，例如 nextsample。此项仅记录计划意向，不会创建仓库或安装任何内容。",
    "newModuleInvalid": "请输入有效且尚未使用的模块代码。",
    "dependencyPending": "等待验证依赖项",
    "intent": "计划意向"
  },
  "fr": {
    "findModules": "Rechercher un module",
    "noMatch": "Aucun module correspondant.",
    "newModule": "Nouveau module",
    "newModuleName": "Code du nouveau module",
    "newModuleHelp": "Saisissez next suivi de 2 à 32 lettres ou chiffres ASCII, par exemple nextsample. Cela ajoute uniquement une intention de planification, sans créer de dépôt ni rien installer.",
    "newModuleInvalid": "Saisissez un code de module valide et inutilisé.",
    "dependencyPending": "Vérification des dépendances en attente",
    "intent": "Intention de planification"
  },
  "ru": {
    "findModules": "Найти модуль",
    "noMatch": "Подходящих модулей нет.",
    "newModule": "Новый модуль",
    "newModuleName": "Код нового модуля",
    "newModuleHelp": "Введите next и затем 2–32 буквы или цифры ASCII, например nextsample. Это только намерение для плана: репозиторий не создаётся и ничего не устанавливается.",
    "newModuleInvalid": "Введите допустимый и свободный код модуля.",
    "dependencyPending": "Требуется проверка зависимостей",
    "intent": "Намерение для плана"
  }
})) Object.assign(locale[id],extras);
  for (const [id,extras] of Object.entries({
  "en": {
    "guideSources": "Repositories for selected modules",
    "guideDirectory": "Browse GitHub repositories",
    "guideClone": "On GitHub, use Code to copy the clone command for a repository you can access. Run it locally and follow that repository’s README.",
    "localDevTitle": "Local developer pilot",
    "localDevHelp": "For a disposable developer workspace, follow the NextSetup developer guide. Its local superadmin uses a unique password generated per installation. It is not an institution account. Keep its credentials off GitHub.",
    "localDevLink": "Open NextSetup on GitHub",
    "localDevLimits": "The pilot starts the baseline only. A repository link is not proof that its features are installed or enabled. Start and verify additional module services using their own instructions."
  },
  "tr": {
    "guideSources": "Seçilen modüllerin depoları",
    "guideDirectory": "GitHub depolarına göz at",
    "guideClone": "GitHub’da erişebildiğiniz deponun Code menüsünden klonlama komutunu kopyalayın. Komutu bilgisayarınızda çalıştırın ve deponun README dosyasını izleyin.",
    "localDevTitle": "Yerel geliştirici pilotu",
    "localDevHelp": "Geçici bir geliştirme ortamı için NextSetup geliştirici kılavuzunu izleyin. Yerel superadmin hesabı her kurulumda üretilen benzersiz bir parola kullanır. Bu bir kurum hesabı değildir. Kimlik bilgilerini GitHub’a koymayın.",
    "localDevLink": "NextSetup’ı GitHub’da aç",
    "localDevLimits": "Pilot yalnızca temel ortamı başlatır. Bir depo bağlantısı, özelliklerin kurulu veya etkin olduğunu göstermez. Ek modül servislerini kendi yönergeleriyle başlatıp doğrulayın."
  },
  "de": {
    "guideSources": "Repositorys der ausgewählten Module",
    "guideDirectory": "GitHub-Repositorys durchsuchen",
    "guideClone": "Kopieren Sie unter Code den Klonbefehl eines zugänglichen Repositorys. Führen Sie ihn lokal aus und folgen Sie dessen README.",
    "localDevTitle": "Lokaler Entwicklerpilot",
    "localDevHelp": "Folgen Sie der NextSetup-Entwickleranleitung. Der lokale superadmin ist kein Institutionskonto und erhält pro Installation ein neues Passwort. Zugangsdaten gehören nicht auf GitHub.",
    "localDevLink": "NextSetup auf GitHub öffnen",
    "localDevLimits": "Der Pilot startet nur die Basis. Ein Repository-Link bestätigt keine Installation. Zusätzliche Dienste gemäß eigener Anleitung starten und prüfen."
  },
  "ar": {
    "guideSources": "مستودعات الوحدات المحددة",
    "guideDirectory": "تصفح مستودعات GitHub",
    "guideClone": "انسخ أمر الاستنساخ من قائمة Code لمستودع يمكنك الوصول إليه. نفّذه محليًا واتبع تعليمات README.",
    "localDevTitle": "تجربة تطوير محلية",
    "localDevHelp": "اتبِع دليل NextSetup للمطورين. يُنشأ لكل تثبيت رمز مرور فريد لحساب superadmin المحلي، وهو ليس حسابًا مؤسسيًا. لا تضع بيانات الدخول على GitHub.",
    "localDevLink": "افتح NextSetup على GitHub",
    "localDevLimits": "تشغّل التجربة المكونات الأساسية فقط. رابط المستودع لا يثبت تثبيت الميزات. شغّل الخدمات الإضافية وتحقق منها وفق تعليماتها."
  },
  "ku": {
    "guideSources": "Depoyên modulên hilbijartî",
    "guideDirectory": "Li depoyên GitHub binêre",
    "guideClone": "Ji menuya Code ya depoyeke ku tu dikarî bibînî fermana klonkirinê kopî bike, li ser komputera xwe bimeşîne û README bişopîne.",
    "localDevTitle": "Ceribandina herêmî ya pêşdebirinê",
    "localDevHelp": "Rêbera NextSetup bişopîne. Ji bo her sazkirinê şîfreyeke nû ji bo superadmin ya herêmî tê çêkirin. Ev hesabê saziyê nîne. Agahiyên têketinê nexîne GitHub.",
    "localDevLink": "NextSetup li GitHub veke",
    "localDevLimits": "Ceribandin tenê bingeha pergalê dide destpêkirin. Girêdana depoyê ne delîla sazkirinê ye. Xizmetên din li gorî rêberên wan biceribîne."
  },
  "es": {
    "guideSources": "Repositorios de los módulos seleccionados",
    "guideDirectory": "Explorar repositorios en GitHub",
    "guideClone": "En Code, copia el comando para clonar un repositorio al que tengas acceso. Ejecútalo localmente y sigue su README.",
    "localDevTitle": "Piloto local de desarrollo",
    "localDevHelp": "Sigue la guía de NextSetup. El superadmin local recibe una contraseña única por instalación; no es una cuenta institucional. No subas credenciales a GitHub.",
    "localDevLink": "Abrir NextSetup en GitHub",
    "localDevLimits": "El piloto arranca solo el entorno base. Un enlace no acredita una instalación. Inicia y verifica los servicios adicionales según sus instrucciones."
  },
  "ja": {
    "guideSources": "選択したモジュールのリポジトリ",
    "guideDirectory": "GitHub リポジトリを参照",
    "guideClone": "アクセスできるリポジトリの Code メニューからクローン用コマンドをコピーします。ローカルで実行し、README に従ってください。",
    "localDevTitle": "ローカル開発パイロット",
    "localDevHelp": "NextSetup の開発ガイドに従ってください。ローカル superadmin は組織アカウントではなく、インストールごとに固有のパスワードを使います。認証情報を GitHub に載せないでください。",
    "localDevLink": "GitHub で NextSetup を開く",
    "localDevLimits": "パイロットで起動するのは基本環境のみです。リンクはインストールの証明ではありません。追加サービスは個別の手順で起動し、確認してください。"
  },
  "zh-CN": {
    "guideSources": "所选模块的仓库",
    "guideDirectory": "浏览 GitHub 仓库",
    "guideClone": "从有权访问的 GitHub 仓库的 Code 菜单复制克隆命令，在本地运行，并遵循仓库中的 README。",
    "localDevTitle": "本地开发试点",
    "localDevHelp": "请遵循 NextSetup 开发指南。每次安装都会为本地 superadmin 生成唯一密码。它不是机构账户。请勿将凭据上传到 GitHub。",
    "localDevLink": "在 GitHub 打开 NextSetup",
    "localDevLimits": "试点只启动基础环境。仓库链接不代表功能已安装或启用。请按各模块说明启动并验证其他服务。"
  },
  "fr": {
    "guideSources": "Dépôts des modules sélectionnés",
    "guideDirectory": "Parcourir les dépôts GitHub",
    "guideClone": "Dans Code, copiez la commande de clonage d’un dépôt auquel vous avez accès. Exécutez-la localement et suivez son README.",
    "localDevTitle": "Pilote de développement local",
    "localDevHelp": "Suivez le guide NextSetup. Le superadmin local reçoit un mot de passe unique à chaque installation. Ce n’est pas un compte institutionnel. Ne publiez aucun identifiant sur GitHub.",
    "localDevLink": "Ouvrir NextSetup sur GitHub",
    "localDevLimits": "Le pilote ne démarre que le socle. Un lien ne prouve aucune installation. Démarrez et vérifiez les services supplémentaires selon leur documentation."
  },
  "ru": {
    "guideSources": "Репозитории выбранных модулей",
    "guideDirectory": "Посмотреть репозитории GitHub",
    "guideClone": "В меню Code скопируйте команду клонирования доступного репозитория. Выполните её локально и следуйте README.",
    "localDevTitle": "Локальный пилот для разработчиков",
    "localDevHelp": "Следуйте руководству NextSetup. Локальный superadmin получает уникальный пароль при каждой установке и не является учётной записью учреждения. Не публикуйте данные доступа на GitHub.",
    "localDevLink": "Открыть NextSetup на GitHub",
    "localDevLimits": "Пилот запускает только базовую среду. Ссылка не подтверждает установку. Дополнительные службы запускайте и проверяйте по их документации."
  }
})) Object.assign(locale[id],extras);
  const supported=Object.freeze(["en","tr","de","ar","ku","es","ja","zh-CN","fr","ru"]);
  function resolveLocale(requested) {
    const lang=supported.includes(requested)?requested:"en";
    const pack=locale[lang];
    const t=key=>pack?.[key]??locale.en[key]??key;
    return {lang,dir:lang==="ar"?"rtl":"ltr",t};
  }
  function applyLocale(doc,requested) {
    const selected=resolveLocale(requested);
    doc.documentElement.lang=selected.lang;
    doc.documentElement.dir=selected.dir;
    doc.querySelectorAll("[data-i18n]").forEach(el=>{el.textContent=selected.t(el.dataset.i18n);});
    doc.querySelectorAll("[data-i18n-aria]").forEach(el=>{el.setAttribute("aria-label",selected.t(el.dataset.i18nAria));});
    return selected;
  }
  function wireCatalogFailure(doc) {
    const picker=doc.getElementById("lang");
    const status=doc.getElementById("catalog-status");
    status.dataset.i18n="catalogUnavailable";
    status.hidden=false;
    const update=()=>applyLocale(doc,picker.value);
    picker.addEventListener("change",update);
    update();
  }
  function normalizeNewModule(value, profile=catalog) {
    if(typeof value!=="string")throw new TypeError("Invalid new module");
    const slug=value.trim().toLowerCase();
    if(!/^next[a-z0-9]{2,32}$/.test(slug) || Object.hasOwn(profile.labels||{},slug) || profile.targets.includes(slug))
      throw new TypeError("Invalid new module");
    return slug;
  }
  function dependencyPlan(selected, profile = catalog, newModule = "") {
    const input=Array.isArray(selected)?[...new Set(selected)]:[selected];
    if ((!input.length && !newModule) || !input.every(target=>typeof target==="string" &&
      /^next[a-z0-9]{1,32}$/.test(target)&&profile.targets.includes(target))) throw new TypeError("Unknown module");
    const targets=profile.targets.filter(id=>input.includes(id));
    const intent=newModule?normalizeNewModule(newModule,profile):"";
    const completed = new Set();
    const visiting = new Set();
    const pending = new Set();
    const ordered = [];
    const visit = id => {
      if (completed.has(id)) return true;
      if (visiting.has(id)) throw new TypeError("Dependency cycle");
      if (!Object.hasOwn(profile.requirements,id)) {
        if (!profile.targets.includes(id)) throw new TypeError("Unknown dependency");
        pending.add(id);
        return false;
      }
      visiting.add(id);
      const allReviewed=profile.requirements[id].map(visit).every(Boolean);
      visiting.delete(id);
      if(!allReviewed){pending.add(id);return false;}
      completed.add(id);
      ordered.push(id);
      return true;
    };
    // A stable order gives CLI and browser the same dependency preview.
    const required=profile.workspaceRequired||[];
    profile.defaults.forEach(visit);
    required.forEach(visit);
    targets.forEach(visit);
    if(intent)pending.add(intent);
    const extras=ordered.filter(id=>!targets.includes(id) && !profile.defaults.includes(id) && !required.includes(id));
    return Object.freeze({targets,defaults:[...profile.defaults],required:[...required],extras,ordered,pending:[...pending],newModule:intent});
  }
  function plannerCommand(selected, startCore=false, newModule="") {
    const chosen=dependencyPlan(selected,catalog,newModule);
    const flags=chosen.targets.flatMap(id=>["--module",id]);
    if(chosen.newModule) flags.push("--new-module",chosen.newModule);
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
  function moduleSource(id, profile=catalog) {
    if (!profile.targets.includes(id)) return null;
    const sources=profile.publicSourceRepositories || {};
    if (!Object.hasOwn(sources,id)) return null;
    const name=sources[id];
    if (typeof name!=="string" || !/^next[a-z0-9]+$/i.test(name) || name.toLowerCase()!==id) return null;
    return "https://github.com/human-centered-computing/"+name;
  }
  function wire(doc) {
    const $=id=>doc.getElementById(id);
    const lang=$("lang"), modules=$("modules"), platform=$("platform"), ok=$("approved");
    const moduleOptions=$("module-options"), search=$("module-search"), newOn=$("new-on"), newCode=$("new-module");
    modules.disabled=false;
    const command=$("command"), copy=$("copy"), planCommand=$("plan-command"), copyPlan=$("copy-plan");
    const label=id=>catalog.labels[id]||id;
    $("catalog-status").hidden=true;
    const choices=catalog.targets.map(id=>{
      const control=doc.createElement("input");
      control.type="checkbox"; control.name="module"; control.value=id; control.checked=id==="nextdeveloper";
      const item=doc.createElement("label");
      item.className="target-option"; item.append(control,doc.createTextNode(" "+label(id)));
      moduleOptions.append(item);
      return {control,item};
    });
    function renderList(el, entries) {
      el.replaceChildren(...entries.map(value=>{
        const li=doc.createElement("li");li.textContent=value;return li;
      }));
    }
    const change=()=>{
      const language=applyLocale(doc,lang.value);
      const t=language.t;
      const query=search.value.trim().toLowerCase();
      choices.forEach(({control,item})=>{item.hidden=!!query && !label(control.value).toLowerCase().includes(query) && !control.value.includes(query);});
      $("module-search-status").textContent=choices.some(({item})=>!item.hidden)?"":t("noMatch");
      const selected=choices.filter(({control})=>control.checked).map(({control})=>control.value);
      $("module-sources").replaceChildren(...selected.flatMap(id=>{
        const url=moduleSource(id);
        if (!url) return [];
        const li=doc.createElement("li"), link=doc.createElement("a");
        link.href=url; link.textContent=label(id); li.append(link);
        return [li];
      }));
      $("new-fields").hidden=!newOn.checked;
      newCode.disabled=!newOn.checked;
      let intent="", invalidIntent=false;
      if(newOn.checked) {
        try { intent=normalizeNewModule(newCode.value); }
        catch { invalidIntent=true; }
      }
      newCode.setAttribute("aria-invalid",String(invalidIntent));
      $("new-module-status").textContent=invalidIntent?t("newModuleInvalid"):"";
      const canPlan=!invalidIntent&&(selected.length>0||!!intent);
      renderList($("defaults"),catalog.defaults.map(label));
      renderList($("required"),catalog.workspaceRequired.map(label));
      $("dependency-status").textContent="";
      if (canPlan) {
        const plan=dependencyPlan(selected,catalog,intent);
        renderList($("dependencies"),plan.extras.length?plan.extras.map(label):[t("none")]);
        const summary=plan.targets.length?t("selected")+": "+plan.targets.map(label).join(", ")+". ":"";
        const proposal=plan.newModule?t("intent")+": "+plan.newModule+". ":"";
        $("recipe").textContent=summary+proposal+t("unverified");
        if(plan.pending.length)$("dependency-status").textContent=t("dependencyPending")+": "+plan.pending.map(label).join(", ");
      } else {
        renderList($("dependencies"),[]);
        $("recipe").textContent=invalidIntent?t("newModuleInvalid"):t("select");
      }
      $("platform-help").textContent=["mac","windows","linux"].includes(platform.value)?t(platform.value):t("notMac");
      planCommand.textContent=canPlan?plannerCommand(selected,false,intent):"";
      planCommand.hidden=!canPlan;
      copyPlan.disabled=!canPlan;
      $("plan-copy-status").textContent="";
      const supportedPlatform=platform.value==="mac";
      const show=supportedPlatform&&ok.checked&&canPlan;
      command.textContent=show?plannerCommand(selected,true,intent):"";
      $("official-alternative").hidden=!show;
      $("official-command").textContent=show?macGuidedCommand():"";
      command.hidden=!show; copy.disabled=!show;
      $("install-status").textContent=!canPlan?(invalidIntent?t("newModuleInvalid"):t("select")):!supportedPlatform?t("notMac"):show?t("ready"):t("hidden");
      $("copy-status").textContent="";
    };
    [lang,platform,ok,newOn,...choices.map(({control})=>control)].forEach(el=>el.addEventListener("change",change));
    [search,newCode].forEach(el=>el.addEventListener("input",change));
    function copyHandler(button, contents, status) {
      button.addEventListener("click",async()=>{
        if (button.disabled) return;
        const {t}=resolveLocale(lang.value);
        try { await navigator.clipboard.writeText(contents.textContent); status.textContent=t("copied"); }
        catch { status.textContent=t("manual"); contents.focus(); }
      });
    }
    copyHandler(copy,command,$("copy-status"));
    copyHandler(copyPlan,planCommand,$("plan-copy-status"));
    change();
  }
  return Object.freeze({dependencyPlan,plannerCommand,macGuidedCommand,wire,wireCatalogFailure,resolveLocale,applyLocale,normalizeNewModule,moduleSource,supported,locale});
});
