#!/bin/bash
# 一键把正式版 APK 发布到 Release（纯 bash，无 python 依赖）
# 用法（Git Bash 里）：
#   bash publish-release.sh github    发布到 GitHub Releases
#   bash publish-release.sh gitee     发布到 Gitee Releases
#
# 版本号、tag、更新说明从 version.json 读取；token 从 git 凭据 / ~/.gitee_token 读取。
set -euo pipefail

echo "=== publish-release 启动 ==="
cd "$(dirname "$0")" || exit 1

PLATFORM="${1:-github}"
VFILE="version.json"
APK_NAME="app-release.apk"   # 附件名固定，与 version.json 的 apkUrl 末尾一致

# 本次运行专用临时文件（相对路径，规避 Windows 原生 curl 不识别 /tmp 的问题）
CFG="./.publish_$$_curl.cfg"
TMP_APK=""
cleanup() {
  rm -f "$CFG"
  if [ -n "$TMP_APK" ]; then rm -f "$TMP_APK"; fi
}
trap cleanup EXIT
: > "$CFG"
chmod 600 "$CFG"

# 环境自检
for cmd in curl git grep sed; do
  command -v "$cmd" >/dev/null 2>&1 || { echo "错误：缺少 $cmd"; exit 1; }
done
[ -f "$VFILE" ] || { echo "错误：找不到 $VFILE"; exit 1; }

# Windows schannel 版 curl 在代理 MITM 证书下会报 CRYPT_E_NO_REVOCATION_CHECK，
# 需要 --ssl-no-revoke 跳过吊销检查；其他平台 curl 不支持该参数，这里探测后决定。
CURL=(curl)
if curl --help all 2>/dev/null | grep -q -- '--ssl-no-revoke'; then
  CURL=(curl --ssl-no-revoke)
fi

# 用 sed 从 version.json 提取字段（简单 JSON，逐行取值）
json_str() {
  # $1=key，返回其字符串值
  sed -n "s/.*\"$1\"[[:space:]]*:[[:space:]]*\"\([^\"]*\)\".*/\1/p" "$VFILE" | head -1
}
json_num() {
  sed -n "s/.*\"$1\"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p" "$VFILE" | head -1
}
VNAME=$(json_str versionName)
VCODE=$(json_num versionCode)
CHANGELOG=$(json_str changelog)
TAG="v$VNAME"
[ -n "$VNAME" ] && [ -n "$VCODE" ] || { echo "错误：无法从 version.json 读取 versionName / versionCode"; exit 1; }

# 按版本号精确匹配本次构建的 APK，避免字典序把旧包发出去
APK="app/build/outputs/apk/release/neotv-$VNAME-$VCODE.apk"
if [ ! -f "$APK" ]; then
  echo "错误：找不到与 version.json 匹配的正式包 $APK"
  echo "请先执行 ./gradlew.bat assembleRelease"
  exit 1
fi
echo "版本 $VNAME ($VCODE) · tag $TAG · 包 $APK"

# 把 changelog 里的 \n 转成真实换行，再做 JSON 转义（反斜杠、引号、换行）
esc_json() {
  # version.json 里用字面量 \n 表示换行：先还原为真实换行，再做 JSON 转义
  printf '%s' "$1" | sed 's/\\n/\n/g' | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/\r$//' | awk '{printf "%s\\n", $0}' | sed 's/\\n$//'
}
CHANGELOG_JSON=$(esc_json "$CHANGELOG")

# 从 git 凭据读 token
get_token() {
  printf "protocol=https\nhost=%s\n\n" "$1" | git credential fill 2>/dev/null | sed -n 's/^password=//p' | head -1 || true
}

# 从一个 JSON 里提取 id 字段（第一个 "id": 数字）
extract_id() {
  # 取 JSON 中第一个 "id": 数字（顶层 id）。不能用 .* 贪婪匹配，
  # 否则会匹配到 author.id（Gitee 响应里 author.id 在后面，贪婪 sed 会取到它）。
  grep -o '"id"[[:space:]]*:[[:space:]]*[0-9][0-9]*' | head -1 | grep -o '[0-9][0-9]*$'
}
# 提取 browser_download_url
extract_url() {
  sed -n 's/.*"browser_download_url"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1
}

if [ "$PLATFORM" = "github" ]; then
  REPO="YUN73R/NeoTV"
  API="https://api.github.com/repos/$REPO/releases"
  TOKEN=$(get_token github.com)
  [ -n "$TOKEN" ] || { echo "错误：未找到 GitHub 凭据，请确认 git push 能正常执行"; exit 1; }
  echo "已读取 GitHub 凭据（长度 ${#TOKEN}）"
  # 凭据写入 600 权限的临时配置文件，不出现在 ps / proc / 代理日志里
  {
    printf 'header = "Authorization: Bearer %s"\n' "$TOKEN"
    printf 'header = "Accept: application/vnd.github+json"\n'
  } > "$CFG"

  echo "== 连通性测试 api.github.com =="
  CODE=$("${CURL[@]}" -sSL -K "$CFG" -o /dev/null -w "%{http_code}" --max-time 15 "$API" 2>/dev/null || echo "000")
  echo "  HTTP $CODE"
  if [ "$CODE" = "000" ]; then
    echo "错误：无法连接 api.github.com（网络不通）。请挂代理或换网络后重试。"
    exit 1
  fi

  echo "== 查询 Release $TAG =="
  REL=$("${CURL[@]}" -fsSL -K "$CFG" --max-time 30 "$API/tags/$TAG" 2>/dev/null || true)
  RID=$(printf '%s' "$REL" | extract_id || true)
  if [ -z "$RID" ]; then
    echo "== 创建 Release $TAG =="
    BODY="{\"tag_name\":\"$TAG\",\"name\":\"NeoTV $TAG\",\"body\":\"$CHANGELOG_JSON\",\"draft\":false,\"prerelease\":false}"
    REL=$("${CURL[@]}" -fsSL -K "$CFG" -X POST -d "$BODY" --max-time 30 "$API")
    RID=$(printf '%s' "$REL" | extract_id || true)
    [ -n "$RID" ] || { echo "创建失败：$REL"; exit 1; }
    echo "Release 创建成功 id=$RID"
  else
    echo "Release 已存在 id=$RID"
  fi

  echo "== 删除同名旧附件 =="
  ASSETS=$("${CURL[@]}" -fsSL -K "$CFG" --max-time 30 "$API/$RID/assets")
  # GitHub 返回的是多行格式化 JSON，id 与 name 之间还夹着 node_id 等字段；
  # 先去掉换行与多余空格，再按「id → node_id → name」的固定顺序成对提取。
  {
    printf '%s' "$ASSETS" | tr -d '\r\n' | sed 's/[[:space:]]\{1,\}/ /g' \
      | grep -o '"id": [0-9]*, "node_id": "[^"]*", "name": "[^"]*"' || true
  } | while IFS= read -r line; do
    aid=$(echo "$line" | sed -n 's/.*"id": \([0-9]*\).*/\1/p')
    aname=$(echo "$line" | sed -n 's/.*"name": "\([^"]*\)".*/\1/p')
    if [ "$aname" = "$APK_NAME" ]; then
      "${CURL[@]}" -fsSL -K "$CFG" -X DELETE --max-time 30 "$API/assets/$aid" >/dev/null
      echo "  已删旧附件 $aid"
    fi
  done

  echo "== 上传 APK =="
  UP="https://uploads.github.com/repos/$REPO/releases/$RID/assets?name=$APK_NAME"
  RES=$("${CURL[@]}" -fsSL -K "$CFG" -H "Content-Type: application/octet-stream" -X POST --data-binary "@$APK" --max-time 180 "$UP")
  URL=$(printf '%s' "$RES" | extract_url || true)
  [ -n "$URL" ] || { echo "上传失败：$RES"; exit 1; }
  echo "发布成功：$URL"

elif [ "$PLATFORM" = "gitee" ]; then
  REPO="YUN73R/NeoTV"
  API="https://gitee.com/api/v5/repos/$REPO/releases"
  # Gitee API 需要「私人令牌」，不能用登录密码（git 凭据里存的是登录密码）。
  # 令牌读取优先级：环境变量 GITEE_TOKEN > ~/.gitee_token 文件。
  TOKEN_FILE="$HOME/.gitee_token"
  TOKEN="${GITEE_TOKEN:-}"
  if [ -z "$TOKEN" ] && [ -f "$TOKEN_FILE" ]; then
    TOKEN=$(cat "$TOKEN_FILE" | tr -d '\r\n')
    echo "已从 $TOKEN_FILE 读取令牌"
  fi
  if [ -z "$TOKEN" ]; then
    echo "错误：未找到 Gitee 私人令牌。二选一："
    echo "  1) 临时：GITEE_TOKEN=\"你的令牌\" bash publish-release.sh gitee"
    echo "  2) 永久：echo '你的令牌' > ~/.gitee_token && chmod 600 ~/.gitee_token"
    exit 1
  fi
  echo "已读取 Gitee 令牌（长度 ${#TOKEN}）"

  echo "== 查询 Release $TAG =="
  printf 'url = "%s/tags/%s?access_token=%s"\n' "$API" "$TAG" "$TOKEN" > "$CFG"
  REL=$("${CURL[@]}" -fsSL -K "$CFG" --max-time 30 2>/dev/null || true)
  RID=$(printf '%s' "$REL" | extract_id || true)
  if [ -z "$RID" ]; then
    echo "== 创建 Release $TAG =="
    {
      printf 'url = "%s"\n' "$API"
      printf 'data-urlencode = "access_token=%s"\n' "$TOKEN"
      printf 'data-urlencode = "tag_name=%s"\n' "$TAG"
      printf 'data-urlencode = "target_commitish=main"\n'
      printf 'data-urlencode = "name=NeoTV %s"\n' "$TAG"
    } > "$CFG"
    # body 从 stdin 走 --data-urlencode：\n 还原为真实换行，&/+/% 等由 curl 自动转义
    REL=$(printf '%b' "$CHANGELOG" | "${CURL[@]}" -fsSL -K "$CFG" -X POST --data-urlencode "body@-" --max-time 30)
    RID=$(printf '%s' "$REL" | extract_id || true)
    [ -n "$RID" ] || { echo "创建失败：$REL"; exit 1; }
    echo "Release 创建成功 id=$RID"
  fi

  echo "== 上传 APK =="
  # Gitee 以文件的 basename 作为附件名，先复制成固定名 app-release.apk（与 apkUrl 一致）
  TMP_APK="./.publish_$$_$APK_NAME"
  cp "$APK" "$TMP_APK"
  {
    printf 'url = "%s/%s/attach_files"\n' "$API" "$RID"
    printf 'form = "access_token=%s"\n' "$TOKEN"
  } > "$CFG"
  RES=$("${CURL[@]}" -fsSL -K "$CFG" -F "file=@$TMP_APK;filename=$APK_NAME" --max-time 180)
  URL=$(printf '%s' "$RES" | extract_url || true)
  [ -n "$URL" ] || { echo "上传失败：$RES"; exit 1; }
  echo "发布结果：$URL"

else
  echo "用法：$0 github|gitee"
  exit 1
fi

echo ""
echo "提示：发布后确认 version.json 的 apkUrl 指向该直链，再 git push 即可。"
