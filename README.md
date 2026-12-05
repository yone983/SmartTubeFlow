# SmartTube Flow（非公式・個人用改造版）

> ⚠️ これは [SmartTube](https://github.com/yuliskov/SmartTube)（作者: yuliskov）を個人的に改造した**非公式版**です。
> 本家の作者・プロジェクトとは無関係です。**この版の不具合を本家に報告しないでください。**
> 本家のアプリが欲しい方は、本家のリポジトリから入手してください。

## 本家との違い
- **流れるコメント**（ライブ配信のチャットを画面上に右から左へ流す）
  - プレイヤーのボタンで ON/OFF、長押しで設定
  - 不透明度・文字サイズ・行数・速度・最大表示数・最大文字数・表示範囲・投稿者種別ごとの色・NG ワード／NG ユーザー
- **流れるコメントのアーカイブ対応**（チャットリプレイを再生位置に合わせて流す。シーク対応）
- **配信当時の時刻**（ライブ配信のアーカイブで、操作バー表示中にシークバーの下へ表示。表示形式は自由に指定可）
- **Meta Quest 版**（`SmartTubeFlow_Quest.apk`）
  - 全画面を 1 つのウィンドウにまとめ、「戻る」が正しく効くように
  - 操作バーに巻き戻し／早送りボタン（送り幅は「シーク間隔」の設定）、ダブルタップで送り／戻し
  - シークバーのドラッグは指を離したときに 1 回だけシーク（音の乱れ対策）
  - 検索入力の途中で勝手に検索が始まらないように
- **SmartTube Flow Theater**（Quest 用・試験版、`SmartTubeFlowTheater.apk`）
  - 360° 画像のスカイドームの中に SmartTube Flow の画面を大きく表示
- 別アプリとして共存（パッケージ名 `io.github.yone983.smarttubeflow`、アプリ内の自動更新なし）

設定は「設定 → SmartTube Flow」にまとめています。

## 入手
[Releases](https://github.com/yone983/SmartTubeFlow/releases/latest) から。
Fire TV / Android TV は `SmartTubeFlow.apk`、Meta Quest は `SmartTubeFlow_Quest.apk`。

## ソース
- 改造は `flow` ブランチにあります。Quest 用の没入アプリは `quest-theater/`（別ビルド: Meta Spatial SDK）です。追加コードは主に
  `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/flow/` と
  `smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/ui/widgets/flow/` です。
- サブモジュール MediaServiceCore も改造版（[yone983/MediaServiceCore](https://github.com/yone983/MediaServiceCore) の `flow` ブランチ）を参照しています。

## ライセンス
本家と同じ MIT ライセンスです（[LICENSE](./LICENSE)）。
Copyright (c) 2020-present yuliskov。改造部分も同じ条件で公開します。
無保証です。
