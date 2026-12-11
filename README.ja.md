[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper — 人間中心のソフトウェアファクトリー

![二人が木と銅の試作品を、設計スケッチから試験まで共同で作り、確認しています。](assets/module-cover.jpg)

> 日本語の概要です。詳細仕様、完全な役割表、更新は[英語の正本](README.md)をご覧ください。

NextDeveloper は、人と AI の協働、独立検証、オープンソースでの提供を通じてソフトウェア開発を調整します。他製品のリポジトリや稼働環境は所有せず、各製品が独自のリポジトリ、保守担当、リリース周期、ライセンスを保ちます。

## エンドツーエンドの提供

[改訂に結び付いた提供](docs/END-TO-END-DELIVERY.md)により、実際の製品チェックアウト、12 の人による必須確認、人・AI によるコードの受け入れ、正確なコミットの公開、設定済みのビルド、ヘルス確認、配備、ロールバックが可能になります。承認範囲のタスクごとに明示的に有効化します。合成データによる試行は引き続き利用でき、実機関への展開は別途運用担当者が行います。

[12 の専門作業領域](docs/MODULE-WORKSPACES.md)は、役割別の報告受付、独立した人による判断と履歴を保持します。[ID と権限の例](config/module-access.example.json)を含みます。ローカル試行の報告承認に製品の公開権限は含まれません。

## リリース候補 0.1.0-rc.1 と制限

複数ファイルのバンドル永続化、認証済み ZIP エクスポート、厳密なパスとテストの検証、プロジェクト認可の委任と読取、ログインできない内部ワーカー、現在の改訂で申告された人と AI の貢献集計を追加しました。UI は英語、トルコ語、ドイツ語、アラビア語 RTL です。[リリースと検証](docs/RELEASE-0.1.0-rc.1.md)を参照してください。

Git の基準は合成で、実製品リポジトリをチェックアウトしていません。生成テストは既定で無効で、有効化時は認証情報を持たない使い捨ての実行環境が必要です。自動チェックと AI は人の独立審査を代替しません。非公開プレビューであり、本番配備ではありません。

フェーズ A：`core/` は依存なし Java 21 と受入テスト 12 件、`service/` は Spring Boot 3.4.5 と PostgreSQL 17。NextID OIDC JWT、任意の NextLog 転送、隔離 Git、制限付き自己修正、正確なコミットの安全検査、決定論的モックと設定可能な AI アダプターを備えます。`ui/` は `/nextdeveloper/` に対応します。実 AI の接続には運用担当の設定が必要です。GitHub 書込資格情報、本番承認、NextHuman フェーズ B、NextContribution ブロックチェーン（ローカルモックのみ）は未提供です。

```bash
mvn -B verify
python3 -m unittest discover -s tests -v
docker compose up -d --build
./scripts/docker-smoke-test.sh
```

## 役割と作業領域

| 役割 | 主要な作業領域 | 担当概要 |
| --- | --- | --- |
| オーケストレーター | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | 割り当て、依存、引継ぎ、エスカレーションと正確な改訂の参照を管理します。権限拡大、自己承認は行いません。 |
| アナリスト | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | ニーズ、要件、代替案、再利用、リスクと受入基準を調査し、案件の分析を審査に提出します。分析は開発の承認ではありません。 |
| 人間中心の変革アーキテクト | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | 人のニーズを起点に変革や現状維持を比較し、権利、便益、害の測定指標を記録します。NextResult と NextAudit と連携し、技術設計の役割を代替しません。 |
| アーキテクト | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | 審査済み要件をドメイン境界、データ所有、契約、性能、回復力の設計に変換し、ADR と代替案を審査に提出します。 |
| UX/UI デザイナー | [NextDesign](https://github.com/human-centered-computing/nextdesign) | 独自の導線、情報設計、体験、UI を設計し、アクセシビリティとローカライズを検証して人の承認を得ます。専有 UI は複製しません。 |
| 開発者 | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | 承認範囲を製品リポジトリに実装し、由来と再現可能な確認結果を PR で提出します。自己承認や自律公開は行いません。 |
| オープンソース専門担当 | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Core とアップストリームを比較し、版、ライセンス、依存、保守、安全、適応範囲を記録します。履歴と帰属を保ち、提案を審査に提出します。 |
| テスト担当 | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | 機能、統合、回帰、性能、アクセシビリティを独立に検証し、改訂、手順、結果、失敗、限界、再検証を残します。 |
| セキュリティ担当 | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | 承認範囲で脅威、個人情報、アクセス、供給網を検討し、機密を除いた知見、是正、再検証を記録します。本番アクセスや公開権限はありません。 |
| 監査担当 | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | 改訂に対応する根拠、ライセンス、ガバナンスを独立審査し、利害関係や限界を記録します。対象を変更せず、自己審査や承認の代替を行いません。 |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | 再現可能なビルド、来歴、環境、配備、ロールバック、監視、バックアップと継続性を整えます。本番やリリースには別途人の承認が必要です。 |
| 人の承認者 | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | 承認済みの人がリスク、独立した根拠、未解決事項と正確な改訂を確認して理由とともに判断します。改訂が変われば再審査し、AI は代替しません。 |

承認者以外は、承認された人、AI、または混合で担当できます。NextDeveloper は記録を複製せず調整し、NextSecurity はテストと安全の両方を担当します。計画対象の分析リンクは運用連携や本番権限を意味しません。

## アーキテクチャ

Java/Spring Boot のモジュラーコア（Temporal は候補）。役割単位の実行、独立審査、人によるリリース承認を採用します。AI 提供元は交換可能です。独自開発とアップストリーム保持型適応、GitHub 優先、ローカル継続、独自 UI、アクセシビリティ、再現可能テスト、安全、ライセンスと貢献・実際の便益の根拠を重視します。

オープンソース公開は審査後です。既定値は AGPL-3.0 で、アップストリームは該当ライセンスを維持します。

[アーキテクチャ](docs/ARCHITECTURE.md) · [ロードマップ](docs/ROADMAP.md) · [役割](agents/README.md) · [作業手順](workflows/README.md) · [セキュリティ](security/README.md) · [HCC ポリシー](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) · [作業領域の修復](docs/PROJECT-WORKSPACE-REPAIR.md)

## API 文書とプライバシー

`/nextdeveloper/<module-id>` に API とガイドのスナップショット、`/nextdeveloper/docs` に機関モジュール一覧があります。改訂、原語へのフォールバック、ローカル取得、契約未公開の通知を提供し、サンプル実行や権限付与は行いません。外部 NextAI マスキングは必須、機関内は設定可能。停止、外部アクセス、サイズ制限は従来支援にも適用されます。 [API の使用](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).
