[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper — 以人为中心的软件工厂

![两人共同开发和审查一个木铜原型，过程从草图延伸到测试。](assets/module-cover.jpg)

> 简体中文概览。完整规范、角色职责表及更新请参阅[英语正本](README.md)。

NextDeveloper 通过人机协作、独立核验和开源交付协调软件工作。它不拥有其他产品的仓库或运行环境；每个产品保留自己的仓库、维护者、发布周期和许可证。

## 端到端交付

[绑定修订版的交付](docs/END-TO-END-DELIVERY.md)增加真实产品检出、12 个人工关口、人或 AI 的代码接入、准确提交发布，以及经配置的构建、健康、部署和回滚。按限定范围的任务显式启用，仍可使用合成试点。机构上线由运营者另行实施。

[12 个专家工作区](docs/MODULE-WORKSPACES.md)按角色接收报告，记录独立人工决定并保留历史。附[身份和权限示例](config/module-access.example.json)。批准试点报告不授权发布产品。

## 候选版本 0.1.0-rc.1 与限制

试点支持持久化多文件包、身份验证后的 ZIP 导出、更严格的路径与测试校验、项目授权的委派与读取、不可登录的内部工作进程，以及当前版本的人与 AI 声明贡献统计。界面提供英语、土耳其语、德语和从右向左的阿拉伯语。参见[发布与验证](docs/RELEASE-0.1.0-rc.1.md)。

Git 基线是合成的，并非指定产品仓库检出。默认禁用生成的测试；启用需要独立、可弃置且无凭据的执行环境。自动检查和 AI 说明不能取代独立人工发布审查。候选版为非公开预览，并非生产上线。

A 阶段：`core/` 为无依赖 Java 21 核心与 12 个验收测试，`service/` 为 Spring Boot 3.4.5 与 PostgreSQL 17，提供 NextID OIDC JWT、可选 NextLog 转发、隔离的 Git 工作区、有界自纠正、针对准确提交的安全扫描和可配置的 AI 适配器及确定性模拟；`ui/` 位于 `/nextdeveloper/`。真实 AI 服务需运营者配置，默认不提供 GitHub 写入凭据、生产授权、NextHuman B 阶段和 NextContribution 区块链（仅本地模拟）。

```bash
mvn -B verify
python3 -m unittest discover -s tests -v
docker compose up -d --build
./scripts/docker-smoke-test.sh
```

## 角色与工作区

| 角色 | 主要工作区 | 职责概览 |
| --- | --- | --- |
| 协调者 | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | 分配任务，管理依赖、交接及升级，并链接准确版本；不得扩大权限或自行批准。 |
| 分析师 | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | 先分析需求、备选方案、复用、风险和验收标准，维护项目目录并将修订提交审查；分析不授权开发。 |
| 以人为中心的转型架构师 | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | 识别根本需求与影响人群，比较转型和不改变的方案，记录权益、效益及伤害指标；协调 NextResult 和 NextAudit，不取代技术架构。 |
| 架构师 | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | 把审查过的需求转换成领域边界、数据归属、契约、性能和韧性设计，记录 ADR 与取舍并提交审查。 |
| UX/UI 设计师 | [NextDesign](https://github.com/human-centered-computing/nextdesign) | 创作用户流程、信息架构、交互与视觉原型，明确无障碍、键盘和本地化要求；取得人工批准，不复制专有界面。 |
| 开发者 | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | 在产品仓库中实现授权范围的代码、测试和文档，保留上游来源；通过 PR 提交验证与限制，不得自行批准或发布。 |
| 开源专家 | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | 评估 Core 和上游，记录版本、许可、依赖、维护、安全与适配边界，保留历史和署名并提交审查。 |
| 测试专家 | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | 独立开展经授权的功能、集成、回归、性能与无障碍评估，记录准确版本、方法、结果、失败、限制和复测。 |
| 安全专家 | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | 在授权范围内检查威胁、隐私、访问与供应链风险，记录脱敏发现、修复和重测；默认无生产访问，不发布。 |
| 审计人员 | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | 独立审查准确版本的证据、许可与治理，记录冲突和限制，不得改变被审查结果、自审或替代人工批准。 |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | 准备可复现构建、制品来历、环境、部署、回滚、监控、备份和连续性；生产访问与发布需另行授权。 |
| 人工审批人 | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | 授权人员审查风险、独立证据、未解决发现和准确制品版本后作决定并记录理由；版本改动须重审。AI 不能替代。 |

除审批人外，专家角色均可由授权人员、AI 或混合工作方承担。NextDeveloper 协调而不复制记录；NextSecurity 同时管理测试与安全。规划模块的分析链接不会赋予生产权限，也不证明运行中集成。

## 架构

Java/Spring Boot 模块化核心，Temporal 为候选。角色执行、独立审查和人工发布审批。可替换的 AI 提供商；自主开发与保留上游的适配。GitHub 优先、支持本地连续性，重视原创体验、无障碍、可复现测试、安全、许可证及贡献与影响证据。

开源发布需审查。默认 AGPL-3.0；上游组件保留其适用许可。

[架构](docs/ARCHITECTURE.md) · [路线图](docs/ROADMAP.md) · [角色](agents/README.md) · [工作流程](workflows/README.md) · [安全](security/README.md) · [HCC 政策](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) · [修复项目工作区](docs/PROJECT-WORKSPACE-REPAIR.md)

## API 文档与隐私

`/nextdeveloper/<module-id>` 展示模块指南和 API 快照；`/nextdeveloper/docs` 列出机构模块。门户显示修订、原语言回退、本地下载和未发布契约提示，不执行示例或授予权限。NextAI 外部遮盖强制，机构内部遮盖可配置；暂停、外部访问和大小控制也适用于旧版辅助。 [API 使用](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).
