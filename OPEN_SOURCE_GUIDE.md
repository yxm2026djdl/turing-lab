# 如何把项目开源到 `yxm2026djdl/turing-lab`

> 目标仓库：<https://github.com/yxm2026djdl/turing-lab>  
> 目标账号：`yxm2026djdl`  
> 仓库名：`turing-lab`  
> 这是一份面向任意项目的 GitHub 开源操作说明；不包含具体项目功能、源码结构或业务内容。  
> 如果你的目标不是这个仓库，把下文的 `turing-lab` 替换成实际仓库名。  
> 本文不是法律意见；涉及第三方代码/许可证时，以许可证原文和正式法律意见为准。

---

## 0. 先确认目标

本文的目标是把本地项目发布到：

```text
https://github.com/yxm2026djdl/turing-lab
```

Git 远端地址：

```text
git@github.com:yxm2026djdl/turing-lab.git
```

预期最终状态：

- 本地项目有完整 Git 历史；
- 远端 `main` 分支包含代码；
- 仓库为 Public；
- 有 LICENSE、README、.gitignore、第三方声明（如有）；
- 没有 API Key、SSH 私钥、密码等敏感信息；
- 视需要创建 Release、GitHub Pages。

**注意：这个仓库当前已经存在。** 下面的命令按“本地项目已存在、GitHub 仓库已存在”的情况写；如果你要新建仓库，也给了新建命令。

---

## 1. 开源前必须准备的文件

推荐最低配置：

```text
LICENSE
README.md
.gitignore
源代码
第三方声明（如使用第三方代码）
CONTRIBUTING.md（推荐）
SECURITY.md（推荐）
```

### 1.1 LICENSE

根目录的 `LICENSE` 必须存在。常见选择：

| 许可证 | 适用场景 |
| --- | --- |
| MIT | 小工具、库、示例、希望广泛使用 |
| Apache-2.0 | 需要明确专利授权的项目 |
| BSD-2/3 | 宽松许可、保留声明 |
| GPL-2.0/3.0 | 希望衍生作品保持开源 |
| LGPL | 库、组件 |
| MPL-2.0 | 文件级 copyleft |

如果没有许可证，公开后别人能看代码，但不一定有明确使用、修改、再分发权。

MIT 示例：将 `<COPYRIGHT_HOLDER>` 替换为你的名字：

```text
MIT License

Copyright (c) 2026 <COPYRIGHT_HOLDER>

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

如果你使用了第三方代码，不要用 MIT 覆盖对方许可证；保留对方 LICENSE，并写 `THIRD_PARTY_NOTICES.md`。

### 1.2 README.md

README 至少说明：

```markdown
# 项目名

一句话说明项目。

## 功能

- ...

## 安装

...

## 运行

...

## 使用示例

...

## 测试

...

## 许可证

MIT，见 LICENSE。

## 第三方

见 THIRD_PARTY_NOTICES.md。
```

### 1.3 .gitignore

```gitignore
# dependencies / build
node_modules/
dist/
build/

# secrets / local config
.env
.env.*
sk-*.txt
*.key
*.pem
id_rsa
id_ed25519

# editor / OS
.vscode/
.idea/
.DS_Store
Thumbs.db

# temp
*.log
*.tmp
_*.js
_*.html
```

但 `.gitignore` 不是安全保证；发布前仍应检查 `git ls-files` 和 Git 历史。

### 1.4 第三方声明

如果使用第三方代码、图片、字体、依赖，请写：

```markdown
## 名称

- 来源：
- 版本 / commit：
- 许可证：
- 使用方式：
- 是否修改：
- 许可证文件路径：
```

保留对方的 LICENSE 和版权声明。

---

## 2. 公开前安全检查

### 2.1 检查当前文件

```powershell
cd <PROJECT_DIR>
git status --short
git ls-files
git grep -n -I -E "api[_-]?key|secret|token|password|passwd|private[_-]?key|BEGIN .*PRIVATE KEY"
```

### 2.2 检查 Git 历史

```powershell
git log -p --all | Select-String -Pattern "api[_-]?key|secret|token|password|BEGIN .*PRIVATE KEY"
```

Git Bash：

```bash
git log -p --all | grep -Ei "api[_-]?key|secret|token|password|BEGIN .*PRIVATE KEY"
```

### 2.3 发现密钥怎么办

1. 立刻吊销/轮换密钥；
2. 检查访问日志；
3. 备份仓库；
4. 用 `git filter-repo` 或 BFG 清理历史；
5. 再推送；
6. 检查 GitHub Secret Scanning 并启用 2FA。

只删除最新文件中的密钥不够，历史仍然可见。

---

## 3. 本地 Git 状态

```powershell
cd <PROJECT_DIR>
git status
git remote -v
git branch --show-current
```

### 3.1 如果还没有 Git 仓库

```powershell
git init
git branch -M main
```

### 3.2 如果已有仓库但 remote 不对

```powershell
git remote -v
git remote set-url origin git@github.com:yxm2026djdl/turing-lab.git
```

### 3.3 如果没有 remote

```powershell
git remote add origin git@github.com:yxm2026djdl/turing-lab.git
```

确认：

```powershell
git remote -v
```

---

## 4. 提交本地代码

```powershell
cd <PROJECT_DIR>
git add .
git status --short
git commit -m "Initial open-source release"
```

注意：

- `git add .` 前一定看 `git status`；
- 不要把 `.env`、密钥、临时文件加入；
- 如果仓库已有历史，保持现有提交历史，除非你明确要重写；
- 不要直接 force push。

---

## 5. 推送到 `yxm2026djdl/turing-lab`

### 5.1 SSH（推荐）

如果 SSH 已配置：

```powershell
git branch -M main
git push -u origin main
```

如果使用指定 key：

```powershell
$env:GIT_SSH_COMMAND='ssh -i "$HOME\.ssh\id_ed25519" -o IdentitiesOnly=yes'
git push -u origin main
```

测试 SSH：

```powershell
ssh -T git@github.com
```

### 5.2 HTTPS

```powershell
git push -u origin main
```

HTTPS 需要 GitHub 登录或 Personal Access Token；不要将 token 写进仓库。

### 5.3 如果远端已有 README 或初始提交

先拉取：

```powershell
git pull --rebase origin main
```

如果历史无关：

```powershell
git pull --allow-unrelated-histories origin main
```

解决冲突后再次 push。

不要用 force push 覆盖远端已有协作者的内容。

### 5.4 PowerShell 中 Git 显示 exit code 1

某些 PowerShell 环境会把 Git 的 stderr 显示成 `NativeCommandError`，甚至显示 exit code 1。先看输出里是否有：

```text
main -> main
```

再查：

```powershell
git log --oneline -1
git ls-remote origin main
```

确认远端提交存在，不要因为错误外观反复 force push。

---

## 6. 将仓库设为 Public

如果目标仓库还是 Private：

### 6.1 网页

```text
GitHub 仓库 → Settings → General → Danger Zone → Change repository visibility → Change to public
```

### 6.2 GitHub CLI

```powershell
gh auth login
gh repo edit yxm2026djdl/turing-lab --visibility public --accept-visibility-change-consequences
```

### 6.3 公开前再次确认

- 历史和当前文件都没有密钥；
- LICENSE 存在；
- 第三方声明正确；
- 没有内部资料、客户数据、隐私文件；
- 没有超过 GitHub 限制的大文件；
- README 不包含敏感路径/凭据。

公开后完整 Git 历史也会被看到。

---

## 7. 设置仓库信息

建议设置：

- Description
- Website（如有）
- Topics
- License（GitHub 会根据 LICENSE 识别）
- Default branch：`main`
- Branch protection（可选）
- Security policy（可选）

---

## 8. 打标签和发布 Release（可选）

```powershell
git tag -a v1.0.0 -m "First open-source release"
git push origin v1.0.0
```

在 GitHub：

```text
Releases → Draft a new release → 选择 v1.0.0 → 填写说明 → Publish release
```

Release 附件不要放私钥/密钥/内部文件。

---

## 9. 可选：GitHub Pages

如果项目需要网页演示：

### 9.1 从仓库根目录发布

```text
Settings → Pages → Build and deployment
Source: Deploy from a branch
Branch: main
Folder: / (root)
```

大约 30–90 秒后访问：

```text
https://yxm2026djdl.github.io/turing-lab/
```

### 9.2 从 gh-pages 分支发布

如果不想把站点文件和源码混在 `main`：

```powershell
git switch -c gh-pages
# 只放站点构建产物
git push -u origin gh-pages
```

然后：

```text
Settings → Pages → Branch: gh-pages
```

不要在 `gh-pages` 中放源码仓库的第二份副本。

### 9.3 GitHub Actions Pages

如果使用自动构建：

```text
Settings → Pages → Source: GitHub Actions
```

在 `.github/workflows/` 添加构建/部署 workflow。

---

## 10. 贡献者协作

建议添加：

```text
CONTRIBUTING.md
SECURITY.md
CODE_OF_CONDUCT.md
.github/ISSUE_TEMPLATE/
.github/pull_request_template.md
```

### 10.1 CONTRIBUTING 示例

```markdown
# Contributing

## Issue

请提供：
- 环境
- 复现步骤
- 期望结果
- 实际结果
- 日志

## Pull Request

1. Fork
2. 创建分支 `git switch -c fix/xxx`
3. 修改并运行测试
4. `git commit -s -m "Fix ..."`
5. 推送并打开 PR
```

### 10.2 DCO / CLA

- DCO：`git commit -s`；
- CLA：如需使用，流程必须清晰公开；
- 小项目不必强制 CLA。

---

## 11. 第三方代码与许可证合规

- 保留原始 LICENSE 和版权声明；
- 更新 `THIRD_PARTY_NOTICES.md`；
- 不要删除第三方源码/许可；
- 不要改第三方许可证；
- 修改第三方代码时记录修改点；
- 图片、字体、音频、数据也要确认授权；
- 依赖清单写清版本；
- 不同许可证可能不兼容，必要时咨询法律意见。

---

## 12. 大文件

GitHub 有单文件和仓库大小限制：

- 小文件直接提交；
- 大文件用 Git LFS；
- 发布包放 Release；
- 不要提交 `node_modules`、`.venv`、模型权重、视频等大文件。

```powershell
git lfs install
git lfs track "*.zip"
git add .gitattributes
```

---

## 13. 泄露密钥后的处理

```powershell
# 备份
git clone --mirror https://github.com/yxm2026djdl/turing-lab.git
```

使用 `git filter-repo`：

```powershell
git filter-repo --path .env --invert-paths
git push --force
```

注意：

- 这会重写历史；
- 先吊销/轮换密钥；
- 先通知协作者；
- 操作前备份；
- 不要继续使用泄露过的密钥。

---

## 14. 给 AI 的操作提示

```text
请按本说明把当前项目开源到 yxm2026djdl/turing-lab。
先检查当前文件和 Git 历史中的密钥，再补 LICENSE、README、.gitignore、SECURITY、CONTRIBUTING 和第三方声明。
不要提交密钥，不要 force push，不要删除第三方许可证。
提交并推送 main；如果仓库是 Private，确认安全后再设为 Public；最后验证 https://github.com/yxm2026djdl/turing-lab 可以访问。
```

---

## 15. 检查清单

- [ ] 当前文件无密钥/敏感信息
- [ ] Git 历史无密钥
- [ ] LICENSE 已添加
- [ ] README 已写清安装/运行/测试
- [ ] .gitignore 正确
- [ ] 第三方声明完整
- [ ] 本地有 Git 历史
- [ ] remote 指向 `git@github.com:yxm2026djdl/turing-lab.git`
- [ ] main 已推送
- [ ] 仓库已设为 Public
- [ ] Release/tag 已创建（可选）
- [ ] Pages 已启用（如需要）
- [ ] 没有 force push/历史破坏
- [ ] 没有删除第三方许可/源码

---

## 16. 最短执行路径

```powershell
cd <PROJECT_DIR>

# 1. 检查
git status --short
git remote -v
git grep -n -I -E "api[_-]?key|secret|token|password|BEGIN .*PRIVATE KEY"

# 2. 准备 LICENSE / README / .gitignore / THIRD_PARTY_NOTICES.md

# 3. 提交
git add .
git status --short
git commit -m "Initial open-source release"

# 4. 指向目标仓库
git remote add origin git@github.com:yxm2026djdl/turing-lab.git
# 已有 remote 时用：
# git remote set-url origin git@github.com:yxm2026djdl/turing-lab.git
git remote -v

# 5. 推送
git branch -M main
git push -u origin main

# 6. 检查安全后设为 Public
# GitHub → Settings → General → Change repository visibility → Public

# 7. 可选
git tag -a v1.0.0 -m "First open-source release"
git push origin v1.0.0
```

完成以上步骤后，你的项目就在：

```text
https://github.com/yxm2026djdl/turing-lab
```

并以公开仓库形式接受访问、Issue 和 Pull Request。
