---
name: release
description: "zero2 的发布流程（定版 + 本地正式版 APK）：versionCode / versionName 默认 patch +1、版本号与发布记录表进同一个定版提交、打 annotated tag vX.Y.Z、本机 assembleRelease 出正式包，默认不推送不上传。触发场景：发布 / 发版 / 出个版本 / release / 升版本号 / 定版 / 打个版本 tag。"
---

# zero2 · 发布（定版 + 本地正式包）

> **这是 AI 技能，不是用户文档。** 它回答「发版时敲什么、按什么顺序」。
> 用户要看的是构建、安装、上真机，那些在 `README.md`「构建」一节。

发布 = 定版（版本号 + 提交 + tag）+ 在本机打正式版 APK，**不是**上传、默认也不是推送。

## 四条硬规则（不得自行放宽）

1. **版本号默认 patch +1**（`0.1.2 → 0.1.3`）。用户明确说了 minor / major / 具体版本才改口径；
   只说「发布」「打 tag」就是 patch。
2. **一定打 tag**：annotated，名字 `vX.Y.Z`，message 用「`vX.Y.Z` · 一句话标题」，
   且必须指向本次版本提交。
3. **默认只提交，不推送**。用户没说「推送 / push / 推到远端 / 发到 GitHub」就不推，
   把推送命令写进报告让用户自己按。说了才推，且**分支和 tag 都要推**。
4. **暂存区有未提交的东西就停下来提醒**，列明细让用户选（一起发 / 先单独提交 / 先撤掉 / 取消发布）。
   绝不因为「反正要发版」就把工作区其它改动扫进版本提交。

## 版本号只有一个出处在哪

`app/build.gradle.kts`，两行，**必须同时改**：

```kotlin
versionCode = 3            // 整数，每次发版 +1；只增不减，绝不复用
versionName = "0.1.2"      // 必须与 tag 去掉前导 v 之后完全一致
```

Android 没有 `package.json` + lockfile 那种多份版本号，**全仓库就这一处**。
改完自查一遍，别只改了一半：

```bash
grep -n "versionCode\|versionName" app/build.gradle.kts
```

`versionCode` 与 `versionName` 的关系不用精确匹配（0.1.10 的 code 也不必是 110），
但 **`versionCode` 必须严格大于上一版**，否则覆盖安装会被系统拒掉。

## 步骤

**0 · 预检**

```bash
git status --porcelain                  # XY 里 X=暂存、_X=工作区、??=未跟踪
git diff --cached --name-only           # 暂存区明细（硬规则 4 的判据）
git tag --list "v*" --sort=-v:refname | head -5
```

- **暂存区非空 → 停下**，按硬规则 4 提问。
- 工作区有改动 / 未跟踪文件 → 不阻断，但报告里要点明「它们没进这个 tag」，别让用户误会。
- 不在 `main` → 提一句，不阻断。
- 上一版 tag 与 `versionName` 对不上 → 让用户定基准，别猜。

**1 · 改版本号与发布记录**

`app/build.gradle.kts` 的 `versionCode` +1、`versionName` 改成新版本；同时在 `ai/skills/release.md`
底部「发布记录」表补一行 `| vX.Y.Z | 当天日期 | 一句话内容 |`。

**2 · 只提交这两个文件**

```bash
git add app/build.gradle.kts ai/skills/release.md
git commit -m "chore(release): vX.Y.Z"
```

提交信息固定 `chore(release): vX.Y.Z`（格式见 `AGENTS.md`「提交信息」）。
版本号本身就是标题，别再往里塞一段改动描述——真正的说明在 tag message 里。
**发布记录表必须和版本号进同一个提交**，不要再单开 `docs(release): 发布记录补上 vX.Y.Z`，
一个版本只留一条定版提交，tag 也指向它。

**3 · 打 annotated tag**

```bash
git tag -a vX.Y.Z -m "vX.Y.Z · 一句话标题"
```

一句话标题写**用户能看懂的那件事**，不是文件清单。例：
`v0.1.2 · 图标换成「桌面快照」方案 D，设计稿目录不入库`

**4 · 打正式版本地 APK**

定版之后才构建，顺序不能反：tag 打的是源码状态，不是产物。

```bash
./gradlew :app:assembleRelease --console=plain
# 签名靠 keystore.properties；缺失时 AGP 出 app-release-unsigned.apk
src=app/build/outputs/apk/release/app-release.apk
test -f "$src" || { echo "缺少 keystore.properties，产出的是未签名包，先补签名材料"; exit 1; }
ver=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts)
mv "$src" "app/build/outputs/apk/release/zero2-$ver.apk"
# 产物：app/build/outputs/apk/release/zero2-$ver.apk（与 CI 同名）
```

- 命名与 CI（`.github/workflows/release.yml`）一致：`zero2-$ver.apk`，例如 `zero2-0.1.7.apk`。
  Gradle 侧改不了名（AGP 的 VariantOutput 没有 `outputFileName`），所以和 CI 一样出包后改名；
  这里用 `sed` 而非 `grep -oP`，因为 macOS 自带的 BSD grep 不支持 `-P`。
- 正式包必须是签名包：仓库根的 `keystore.properties`（gitignored）存在且 `storeFile` 非空时
  AGP 才出 `app-release.apk`；缺失时回落 `app-release-unsigned.apk`、不报错，上面的检查会拦下来。
  `*.jks` 与 `keystore.properties` 绝不提交。
- 需要 JDK 17 + Android SDK，环境变量按 `README.md`「环境要求」配；`local.properties` 不入库。
- 只在本机出包，不上传、不投递；`build/` 已 gitignored，打包不会弄脏工作区。

**5 · 自查**

```bash
git cat-file -t vX.Y.Z          # 必须是 tag，不能是 commit（轻量 tag）
git rev-list -n1 vX.Y.Z         # 必须等于 HEAD
grep -n "versionName" app/build.gradle.kts
ls -lh app/build/outputs/apk/release/zero2-*.apk
git status --short              # 工作区应当干净
```

**6 · 报告**

汇报里必须包含：新版本号与 `versionCode`、tag 名与指向的 commit、本地 APK 路径与签名状态、
**未推送未上传**这个事实，以及要推送时的命令（分支 + tag 两条）：

```bash
git push -u origin main
git push origin vX.Y.Z
```

## 发布不做什么

- **定版前不构建**。别为了让 APK 里的版本号对上而先 build：tag 打的是源码状态，不是产物。
  定版完成后按步骤 4 只打正式版本地 APK，不打 debug 包。
- **不上传、不投递**。APK 只留在 `app/build/outputs/apk/release/`，GitHub Release / 盒子安装
  都是下一步的事。
- **不推送**（硬规则 3）。
- **不批量 add**。
- **不重写已推送的 tag**。要改就发下一个 patch，别 `push --force` 一个 tag。

## 为什么文件必须在这个路径

全局的 release 触发器按 `<仓库根>/ai/skills/<名字>.md` 找仓库技能。
放进子目录（`ai/skills/release/SKILL.md`）它就找不到，会退回通用兜底，
读不到本仓库的四条硬规则和版本号出处。**别再挪回子目录。**

## 发布记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v0.1.1 | 2026-12-10 | 首版：V1「带」、frecency 排序、色标签名缓存、`<queries>` 包可见性 |
| v0.1.2 | 2026-12-10 | 图标换成「桌面快照」方案 D（自适应三层 + 23~25 回落 + 320×180 横幅）；`prototype/` 不入库；README 隐私清理后压平历史 |
| v0.1.3 | 2026-12-10 | 无功能改动：release 签名 + GitHub Actions 流水线（打 tag 自动出签名包并挂 Release） |
| v0.1.4 | 2026-12-10 | Release 附件名带上版本，改成 `zero2-X.Y.Z.apk` |
| v0.1.5 | 2026-12-12 | 桌面操作栏成形：顶部透明横条，隐藏 / 卸载 / 恢复隐藏，去掉置顶 |
| v0.1.6 | 2026-12-22 | 空桌面改成静态种子图；应用列表落盘缓存并开机预热，冷启动首帧直接进桌面 |
| v0.1.7 | 2026-12-24 | 长按 OK 打开操作栏 |
| v0.1.8 | 2026-12-25 | 无功能改动：晴空描边桌面版重新定版，右下版本行改为 `by tiantian vX.Y.Z` |
| v0.1.9 | 2026-12-25 | 电池判定改认电压并核对内核供电类型；焦点态简化为放大加 8% 透明白底选框 |
| v0.1.10 | 2026-12-31 | 精简桌面（去掉设置齿轮、品牌字与时钟，图标缩小一档）；debug 包左下显示 `DEBUG 模式 IP` |
| v0.1.11 | 2027-01-01 | 触屏左右滑、长按弹菜单与点空白收起；图标按屏宽在 192/256/384/512 中选档，缓存索引升 v2 |
| v0.1.12 | 2027-01-01 | frecency 计数落盘 `zero2_prefs`，进程重启后排序不再归零 |
