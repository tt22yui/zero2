# AGENTS.md · zero2 仓库入口

给所有 AI 编码助手（Claude Code / Codex / Cursor / Gemini CLI / Copilot…）和人的极简入口。
这里不复制正文，避免多份漂移。

## 先读哪里

| 要做什么 | 读这个 |
| --- | --- |
| 发布 / 发版 / 打 tag / 定版 | `ai/skills/release.md` |
| 构建、装到盒子上 | `README.md` 的「构建」一节 |
| 改配色、背景、图标、设计 token | `README.md` 的「背景就是『你装了什么』」「设计 token」「图标与横幅」三节 |
| 想改视觉/交互 | 先在 `prototype/` 里定稿（该目录**不入库**），再落 Compose |
| 写 commit message | 本文件「提交信息」一节 |

## 三条最高危红线

其余都是「读错就做错」，只有这三条是「忘了就出事」。

1. **发布 = 定版，不是打包/上传/推送**：改 `app/build.gradle.kts` 的 `versionCode` + `versionName`
   （默认 patch +1）并在 `ai/skills/release.md` 的发布记录表补一行 → 只提交这两个文件 → 打 annotated tag `vX.Y.Z`。用户没说「推送」就**不推送**。
   详见 `ai/skills/release.md`。
2. **只提交本次涉及的文件，禁止 `git add -A` / `git add .`**。
3. **暂存区有未提交的内容就先停下提醒**，列明细让用户决定，绝不把别的改动卷进版本提交。

## 提交信息

Conventional Commits，与 `zgit` / `zulu` 同一套：**`<type>(<scope>): <中文一句话>`**。

- `type` 只用这几个：`feat` `fix` `refactor` `perf` `docs` `test` `build` `ci` `chore`。
- `scope` 可省；写就写模块名（`app` / `icon` / `ci` / `release` / `docs` …）。
- 标题说**改了什么**，正文说**为什么**和踩到的坑。正文有多段时写临时文件
  `git commit -F <file>`，别在 `-m` 里塞换行（正文里的缩进和列表会被压平）。
- 定版固定 `chore(release): vX.Y.Z` —— 版本号交给 tag，标题不重复写说明。
- 反例（本仓库 2026-12-10 之前的样子，已重写）：`定版 0.1.3`、`接上 release 签名`。
  裸中文标题没有 type，`git log --grep` 和按类型过滤都用不了。

## 文案口径

README、代码注释、提交信息里只描述**这个项目自己是什么**，不写与外部实现的对照句：
不出现「仿 X」「参考 X」「与 X 一致」「重写自 X」以及「X 是怎么做的，我们不一样」。

去掉参照系不只是少一层麻烦：读者不该先了解另一个 App 才能读懂这里的取舍。
删掉对照之后，「背景是可见应用集合的纯函数」这种话反而更准 —— 它描述的是规则本身。

**技术结论必须留下**，只是不要再加「所以我们和 X 的做法不同」那半句。例：
- 留：同包名不同签名会让覆盖安装失败，所以包名加后缀。
- 删：原来那台机器上装着 X 的正版。

**README 有中英两份**（`README.md` / `README.en.md`），改一份必须同时改另一份。两份的
标题层级、小节顺序、表格列数、代码块要一一对应——只改一边就会漂移，漂移过的双语文档
比没有英文版更糟。

## 本仓库已经踩过的坑（改代码前扫一眼）

- **`minSdk 23`**：`VectorDrawable` 的 `<gradient>`（`aapt:attr`）要 **API 24+**，用了会在 6.0 的盒子上
  通胀失败、图标变空。要渐变就走 `layer-list` + `<shape><gradient>`（`GradientDrawable` 从 API 1 就有）。
- **尺寸不写死 px**：一律 `dpPerDesignPx = screenWidthDp / 1920`。写死 `1.5` 只对 240dpi 成立，
  320dpi 的盒子会把图块放大 33%，一屏从七个掉到五个。
- **背景必须是「可见应用集合」的纯函数**：色标按色相排序后签名，集合不变就一帧都不重画。
  别把使用频次、排序、焦点、时间接进背景。
- **`prototype/` 是本机设计稿目录，不入库**（`.gitignore` 已忽略）。文档里出现的路径只指本机产物。
- **release 签名靠仓库根的 `keystore.properties`（gitignored）**，文件缺失时 `assembleRelease` 自动回落未签名包、不报错。
  `*.jks` 与 `keystore.properties` 都**绝不能提交**——泄露等于别人能冒充你发版；keystore 丢了则永远无法再升级这个应用。
- **本机构建要 JDK 17**：`export JAVA_HOME=<JDK 17 目录>`，AGP 8.x 硬要求。`local.properties` 不入库。

## AI 文档结构

现在只有 `ai/skills/release.md` 一个文件。等经验攒够了再拆成
`ai/01-conventions.md`（约定）/ `ai/02-lessons.md`（教训）/ `ai/03-decisions.md`（决策）——
**别先摆空壳**，空壳会跟正文漂移。
