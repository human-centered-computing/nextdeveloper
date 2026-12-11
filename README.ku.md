[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper — Fabrîqeya nermalava mirov-navendî

![Du kes prototîpeke ji dar û sifir, ji xêzikê heta ceribandinê, çêdikin û dinirxînin.](assets/module-cover.jpg)

> Kurteya kurmancî ye. Ji bo taybetmendiyên tam, tabloya rolan û nûvekirinan [README-ya bingehîn a îngilîzî](README.md) bibîne.

NextDeveloper radestkirina nermalavê bi hevkariya mirov û AI, piştrastkirina serbixwe û radestkirina çavkaniya vekirî koordîne dike. Xwediyê depo an hawîrdora hilberên din nîne; her hilber depo, parêzer, rêza weşanê û lîsansa xwe diparêze.

## Radestkirina ji destpêkê heta dawiyê

[Radestkirina girêdayî guhertoyê](docs/END-TO-END-DELIVERY.md) koda hilberê ya rast, 12 kontrolên mirovî, tevlêbûna koda mirov/AI, weşandina commit-a rast û avakirin, tenduristî, belavkirin û vegerandinê yên sazkirî zêde dike. Ji bo her erkê ya sînordar bi awayê eşkere çalak dibe; pîlota sentetîk hîn heye. Sepandina zindî ya saziyê gava cuda ya operator e.

[12 qadên pisporî](docs/MODULE-WORKSPACES.md) raporên sînordar bi rol, biryarên serbixwe yên mirovî û dîroka raporan diparêzin. [Mînakên nasname û destûran](config/module-access.example.json) hene. Erêkirina rapora pîlota herêmî destûra weşandina hilberê nade.

## Namzeta weşanê 0.1.0-rc.1 û sînor

Pîlot pakêtên pirpelî yên domdar, derxistina ZIP ya bi nasname, piştrastkirina hişktir a rê û testan, radestkirin û xwendina bi destûra projeyê, karkerên navxweyî yên bê têketin û jimara beşdariyên diyarkirî yên mirov/AI ji bo guhertoya heyî zêde dike. UI bi îngilîzî, tirkî, almanî û erebî RTL ye. [Weşan û piştrastkirin](docs/RELEASE-0.1.0-rc.1.md) bibîne.

Bingeha Git sentetîk e, depoya hilbera rast nîne. Meşandina testên hilberandî bi awayê standard neçalak e; pêdivî bi meşînereke demkî û bê agahiyên gihîştinê heye. Kontrola otomatîk û notên AI nirxandina serbixwe ya mirovî naguherînin. Ev pêşdîtina taybet e, ne hilberîna zindî ye.

Qonaxa A: `core/` Java 21 bê girêdayî û 12 testên qebûlkirinê; `service/` Spring Boot 3.4.5 û PostgreSQL 17 bi NextID OIDC JWT, şandina vebijarkî ya NextLog, qada Git a cuda, sererastkirina xwe ya sînordar, skana commit-a rast û adapterên AI yên mock û sazkirî; `ui/` li `/nextdeveloper/`. Girêdanên AI yên rast konfigurasyona operator dixwazin. Destûra nivîsandina GitHub, hilberîn, NextHuman Qonax B û blockchain NextContribution (tenê mock-a herêmî) ne amadene.

```bash
mvn -B verify
python3 -m unittest discover -s tests -v
docker compose up -d --build
./scripts/docker-smoke-test.sh
```

## Rol û qadên kar

| Rol | Qada sereke | Kurteya berpirsiyariyê |
| --- | --- | --- |
| Orkestrator | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Peywir, girêdayîtiyê, radestkirin û bilindkirina pirsgirêkan bi rê ve dibe; guhertoyên rast girê dide. Destûra xwe fireh nake û xwe erê nake. |
| Analîst | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Hewcedarî, şert, alternatîf, bikaranîna dubare, rîsk û qebûlkirinê dinirxîne. Analîz destûra pêşvebirinê nade. |
| Mîmarê veguherîna mirov-navendî | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Hewcedariyên bingehîn, alternatîfên tevî bê guherîn, maf, berjewendî û ziraran tomar dike. Bi NextResult û NextAudit re dixebite; ne mîmarê teknîkî ye. |
| Mîmar | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Şertên nirxandî dike sînorên qadê, xwedîtiya daneyan, peyman, performans û berxwedan. ADR û alternatîfan ji bo nirxandinê dişîne. |
| Sêwirînerê UX/UI | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Rê, navrû û prototîpên eslî çêdike; gihîştinbarî, klavye û herêmîkirinê diyarker dike û berî sepandinê erêkirina mirovî digire. Navrûyên taybet kopî nake. |
| Pêşvebir | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Di depoya hilberê de koda bi destûr, test û belgeyan ava dike; esl û piştrastkirinê di PR de qeyd dike. Xwe erê nake û xweser na weşîne. |
| Pisporê çavkaniya vekirî | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Core, çavkaniya jorîn, guherto, lîsans, girêdayîtî, lênihêrîn û ewlehiyê berawird dike. Dîrok û danasînê diparêze û pêşniyarê dide nirxandinê. |
| Pisporê testê | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Fonksiyon, entegrasyon, regresyon, performans û gihîştinbariyê serbixwe piştrast dike; guherto, rêbaz, encam, têkçûn û testkirina nû tomar dike. |
| Pisporê ewlehiyê | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Di qada bi destûr de gef, taybetî, gihîştin û zincîra peydakirinê dinirxîne. Dîtinên paqijkirî, sererastkirin û testkirina nû tomar dike; weşanê erê nake. |
| Audîtor | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Delîlên guhertoya rast, lîsans û rêveberiyê serbixwe dinirxîne; nakokî û sînor nîşan dide. Encamê naguherîne û xwe nanirxîne. |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Avakirina dubarekirinbar, eslê artefaktê, hawîrdor, belavkirin, vegerandin, şopandin, paşvekirin û domdariyê amade dike. Hilberîn û weşan destûra cuda dixwazin. |
| Kesê mirovî yê erêker | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Kesê bi destûr rîsk, delîlên serbixwe, dîtinên vekirî û guhertoya rast dinirxîne, biryar û sedemê tomar dike. Guhertina artefaktê nirxandina nû dixwaze; AI nikare şûna wê bigire. |

Ji bilî erêker, rolên pisporî dikarin ji hêla mirov, AI an aktorê tevlihev ê bi destûr ve bên kirin. NextDeveloper tomar dubare nake; NextSecurity test û ewlehiyê digire. Girêdanên analîza modulan entegrasyona çalak an destûra hilberînê nîşan nadin.

## Avahî

Bingeha modular a Java/Spring Boot; Temporal namzet e. Kar li gorî rolan, nirxandina serbixwe û erêkirina mirovî. Dabînkerên AI dikarin bên guhertin. Pêşvebirina xwecihî an adaptasyona parastina çavkaniyê; GitHub pêşîn e, bi domdariya herêmî, UX/UI ya eslî, gihîştinbarî, testên dubarekirinbar, ewlehî, lîsans û delîlên beşdarî û bandorê.

Weşandina çavkaniya vekirî piştî nirxandinê ye; AGPL-3.0 lîsansa standard e, pêkhateyên jorîn lîsansa xwe diparêzin.

[Avahî](docs/ARCHITECTURE.md) · [Nexşerê](docs/ROADMAP.md) · [Rol](agents/README.md) · [Pêvajoya kar](workflows/README.md) · [Ewlehî](security/README.md) · [Polîtîkayên HCC](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) · [Sererastkirina qada kar](docs/PROJECT-WORKSPACE-REPAIR.md)

## Belgeyên API û taybetî

Rêber û API li `/nextdeveloper/<module-id>` ne; `/nextdeveloper/docs` modulên saziyê rêz dike. Portal guherto, vegera zimanê eslî, daxistina herêmî û agahdariya peymana API ya neweşandî nîşan dide. Mînakan nameşîne û destûr nade. Veşartina derveyî ya NextAI mecbûrî ye û ya navxweyî tê sazkirin; rawestan, gihîştina derveyî û mezinahî ji alîkariya kevn re jî derbas dibin. [Bikaranîna API](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).
