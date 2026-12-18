# AI MOD Creator

[English](README.md) | [日本語](README.ja.md)

[![CI](https://github.com/LIAR0309/minecraft-ai-mod-creator/actions/workflows/ci.yml/badge.svg)](https://github.com/LIAR0309/minecraft-ai-mod-creator/actions/workflows/ci.yml)

**自然言語のリクエストを、モデルが生成したコードを実行することなく、検証済みで永続化される Minecraft アイテムに変換します。**

ステータス：**動作するローカルリリース。** Python と Java の自動検証は含まれていますが、本番利用可能と呼ぶには、実際のゲームでの受け入れテストの記録がまだ必要です。

## 課題

Minecraft の MOD 開発には通常、Java、リソースパックの構造、アイテム登録、テクスチャ、そしてゲームの再起動が必要です。LLM に任意の MOD コードを生成・実行させればその過程は短縮できますが、クラッシュ、パストラバーサル、永続化、セーブデータの整合性といった、許容できないリスクが生じます。

## 解決策

AI MOD Creator は、生成を厳格な `ItemSpec` に限定します。localhost のサイドカーは、構造化されたアイテムデータとテクスチャの提案にのみ AI を使います。どちらも、Fabric MOD がステージングできるようになる前に、スキーマ、意味、バランス、画像、サイズ、ID、パスの検証を通過します。永続化は、クライアントが生成されたリソースパックの再読み込みに成功した後にのみコミットされます。

```mermaid
flowchart LR
    A[Minecraft コマンド] --> B[ローカル FastAPI サイドカー]
    B --> C[LLM の構造化出力]
    C --> D[スキーマ + 意味 + バランスの検証]
    D --> E[テクスチャ生成 + 安全な画像処理]
    E --> F[Fabric によるステージング]
    F --> G[クライアントのリソースパック再読み込み]
    G -->|承認済み| H[アトミックなコミット + 履歴]
    G -->|失敗| I[ロールバック]
```

## AI を活用したエンジニアリング

AI は実装とコンテンツ生成の構成要素であり、安全性やリリース判断の権限者ではありません。開発者がスキーマと信頼境界を定義し、プロバイダーのインターフェースを選び、動作をレビューし、テストを実行し、検証、永続化、ロールバック、トラブルシューティングに責任を持ちます。

AI MOD Creator は、シングルプレイヤー用の Fabric MOD と localhost の FastAPI サイドカーです。`/ai カレーを追加して` のようなコマンドは、厳格で検証済みの `ItemSpec`、生成された 32×32 のテクスチャ、そしてゲームを再起動することなく実際に永続化される Minecraft アイテムになります。

## 機能

- Minecraft Java 26.2、Java 25、Fabric Loader 0.19.3、Fabric API 0.158.0+26.2。
- 日本語と空白に対応した `/ai <自然言語>`。
- `LLMProvider` の背後にある OpenAI Responses Structured Outputs（`gpt-5.6-luna`）。
- `TextureProvider` の背後にある OpenAI の画像生成（`gpt-image-2`）。
- 決定論的なスキーマ、意味、ID、レアリティに基づくバランスの検証。
- Pillow による、中央配置された RGBA 32×32 ニアレストネイバー PNG への安全な変換。
- 汎用ベースアイテム、スタックごとのデータコンポーネント、生成されたリソースパックのライブ再読み込み。
- ワールドごとのレジストリ／履歴、アトミックな書き込み、二相コミット、ロールバック、バックアップ、取り消し（undo）。
- `/aic list`、`info`、`delete`、`undo`、`cancel`、`status`。

## アーキテクチャ

Fabric サーバーは、localhost のサイドカーへバージョン付き WebSocket を開きます。サイドカーは、検証済みのスペックとテクスチャをステージングします。Fabric はテクスチャをクライアントへ送り、クライアントはディレクトリ形式のリソースパックを書き込んで再読み込みします。再読み込み成功の承認があって初めて、レジストリ、履歴、アセットファイルがコミットされます。[architecture](docs/architecture.md)、[pipeline](docs/generation-pipeline.md)、[persistence](docs/persistence.md)、[protocol](docs/protocol.md) を参照してください。

## 必要条件

- Minecraft Java Edition 26.2
- Java 25
- Python 3.11 以降（開発／ソースからのインストール）
- 本番プロバイダー用の OpenAI API キー

## インストール

1. `cd minecraft-mod` の後 `./gradlew build`（Windows では `gradlew.bat build`）で MOD をビルドします。
2. `minecraft-mod/build/libs/aimodcreator-0.1.0.jar` を、Fabric API と一緒にインスタンスの `mods` ディレクトリへ入れます。
3. サイドカーをインストールします：`python -m pip install ./ai-server`。
4. Minecraft を起動する環境に `OPENAI_API_KEY` を設定します。

MOD は `127.0.0.1:8765` のヘルスチェックを行います。利用できない場合は、`python -m ai_mod_creator.main` を起動します。Python 不要のインストールでは、`scripts/build-sidecar.ps1` を実行し、生成された `ai-server.exe` を `.minecraft/config/aimodcreator/ai-server.exe` へコピーしてください。MOD が停止するのは、MOD 自身が起動したプロセスだけです。

## 開発環境のセットアップ

```powershell
cd ai-server
python -m venv .venv
.venv\Scripts\python -m pip install -e ".[dev,bundle]"
.venv\Scripts\python -m pytest
cd ..\minecraft-mod
.\gradlew.bat build
```

オフライン検証ゲートはすべて `scripts/verify.ps1` で実行します。

API を使わない開発用受け入れテストでは、`ai-server/.venv/Scripts/python.exe ai-server/scripts/fake_acceptance_server.py` を起動します。これは注入されたテスト用プロバイダーを使いますが、本番の HTTP/WebSocket、ステージング、リソース再読み込み、コミット、削除、取り消しの経路を実行します。本番設定で選択されることは決してありません。

## API キーの設定

`OPENAI_API_KEY` を設定してください。ソース管理や `config.json` には決して入れないでください。`.env.example` を `.env` にコピーするのは、ローカルでのサイドカー開発の場合だけにしてください。ヘルスレスポンスは準備状況を報告しますが、キーを返すことは決してありません。

## 実行方法

Fabric 26.2 クライアントを起動し、`/aic status` を入力します。次に以下を試してください：

```text
/ai カレーを追加して
/aic list
/aic info curry_a41e67
/aic delete curry_a41e67
/aic undo
```

ID にはランダムなサフィックスが含まれます。`/aic list` で表示された ID を使ってください。

## コマンド

| コマンド | 用途 |
| --- | --- |
| `/ai <prompt>` | 食品または汎用アイテムを生成する |
| `/aic list` | このワールドで生成されたアイテムを一覧表示する |
| `/aic info <id>` | 生成されたスペックの概要を表示する |
| `/aic delete <id>` | レジストリのエントリとライブアセットを削除する |
| `/aic undo` | 直近の生成または削除を取り消す |
| `/aic cancel` | 実行中の生成をキャンセルする |
| `/aic status` | バックエンドとプロバイダーの準備状況を表示する |

## トラブルシューティング

- `Backend: offline`：`.minecraft/config/aimodcreator/ai-server.log` を確認し、Python または同梱の実行ファイルが利用できることを確認してください。
- `API Key...必要`：ランチャーを起動する前に `OPENAI_API_KEY` をエクスポートしてください。
- テクスチャの再読み込み失敗：ゲームがその `resourcepacks` ディレクトリに書き込めることと、`file/aimodcreator-generated` が有効になっていることを確認してください。
- 破損した、または将来のバージョンの JSON は拒否されます。ワールドの `backups` ディレクトリからタイムスタンプ付きファイルを復元してください。

## セキュリティ

サイドカーは localhost のみへのバインドを検証し、モデルが生成したコードを決して実行せず、厳格な Pydantic モデルを使い、ID とパスを検証し、ネットワークペイロードと画像サイズに上限を設け、API キーをログに記録したり返したりしません。MVP は意図的にシングルプレイヤー専用です。[security](docs/security.md) を参照してください。

## ロードマップ

レシピと自然言語による編集は MVP の後に続きます。武器、ブロック、マルチプレイヤー、モブは後のフェーズであり、今日は安全に拒否されます。

## ライセンス

MIT。[LICENSE](LICENSE) を参照してください。
