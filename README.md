# SmartTube Flow（非公式・個人用改造版）

> ⚠️ これは [SmartTube](https://github.com/yuliskov/SmartTube)（作者: yuliskov）を個人的に改造した**非公式版**です。
> 本家の作者・プロジェクトとは無関係です。**この版の不具合を本家に報告しないでください。**
> 本家のアプリが欲しい方は、本家のリポジトリから入手してください。

## 本家との違い
- **流れるコメント**（ライブ配信のチャットを画面上に右から左へ流す）
  - プレイヤーのボタンで ON/OFF、長押しで設定
  - 不透明度・文字サイズ・行数・速度・最大表示数・最大文字数・表示範囲・投稿者種別ごとの色・NG ワード／NG ユーザー
- **配信当時の時刻**（ライブ配信のアーカイブで、操作バー表示中にシークバーの下へ表示）
- 別アプリとして共存（パッケージ名 `io.github.yone983.smarttubeflow`、アプリ内の自動更新なし）

設定は「設定 → SmartTube Flow」にまとめています。

## ソース
- 改造は `flow` ブランチにあります。追加コードは主に
  `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/flow/` と
  `smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/ui/widgets/flow/` です。
- サブモジュール MediaServiceCore も改造版（[yone983/MediaServiceCore](https://github.com/yone983/MediaServiceCore) の `flow` ブランチ）を参照しています。

## ライセンス
本家と同じ MIT ライセンスです（[LICENSE](./LICENSE)）。
Copyright (c) 2020-present yuliskov。改造部分も同じ条件で公開します。
無保証です。
