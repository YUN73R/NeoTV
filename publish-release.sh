#!/bin/bash
# 一键把正式版 APK 发布到 Release（无需浏览器手动上传）
# 用法：
#   ./publish-release.sh github    发布到 GitHub Releases
#   ./publish-release.sh gitee     发布到 Gitee Releases
#
# 版本号、tag、更新说明都从项目根目录 version.json 读取；
# token 从 git 凭据管理器读取（git push 能用就说明凭据有效），无需手动填。
# 需要能访问对应平台的 API（api.github.com / gitee.com/api/v5）。

set -e
cd "$(dirname "$0")"

PLATFORM="${1:-github}"
APK="app-release.apk"
VFILE="version.json"

if [ ! -f "$APK" ]; then
  echo "错误：找不到 $APK，请先把正式包放到项目根目录"
  exit 1
fi
if [ ! -f "$VFILE" ]; then
  echo "错误：找不到 $VFILE"
  exit 1
fi

# 从 version.json 读取 versionName / changelog，tag 用 v<versionName>
VNAME=$(python3 -c 'import json;print(json.load(open("version.json"))["versionName"])')
CHANGELOG=$(python3 -c 'import json;print(json.load(open("version.json")).get("changelog",""))')
TAG="v$VNAME"
echo "版本 $VNAME · tag $TAG · 包 $APK"

if [ "$PLATFORM" = "github" ]; then
  REPO="YUN73R/NeoTV"
  HOST="github.com"
  API="https://api.github.com/repos/$REPO/releases"
  CRED=$(printf "protocol=https\nhost=github.com\n\n" | git credential fill 2>/dev/null || true)
  TOKEN=$(echo "$CRED" | grep '^password=' | sed 's/^password=//')
  if [ -z "$TOKEN" ]; then
    echo "错误：未找到 GitHub 凭据，请先确保 git push 能正常执行"
    exit 1
  fi
  HDR=(-H "Authorization: Bearer $TOKEN" -H "Accept: application/vnd.github+json" -H "X-GitHub-Api-Version: 2022-11-28")

  echo "== 查询 Release $TAG =="
  REL=$(curl -sL "${HDR[@]}" "$API/tags/$TAG")
  RID=$(echo "$REL" | python3 -c 'import sys,json
try: print(json.load(sys.stdin).get("id",""))
except: print("")')
  if [ -z "$RID" ]; then
    echo "== 创建 Release $TAG =="
    BODY=$(python3 -c 'import json,sys;print(json.dumps({"tag_name":sys.argv[1],"name":"NeoTV "+sys.argv[1],"body":sys.argv[2],"draft":False,"prerelease":False}))' "$TAG" "$CHANGELOG")
    REL=$(curl -sL "${HDR[@]}" -X POST "$API" -d "$BODY")
    RID=$(echo "$REL" | python3 -c 'import sys,json
try: print(json.load(sys.stdin).get("id",""))
except: print("")')
    if [ -z "$RID" ]; then
      echo "创建失败：$REL"
      exit 1
    fi
    echo "Release 创建成功 id=$RID"
  else
    echo "Release 已存在 id=$RID，继续上传 APK"
  fi

  echo "== 上传 APK =="
  UP="https://uploads.github.com/repos/$REPO/releases/$RID/assets?name=$APK"
  RES=$(curl -sL "${HDR[@]}" -H "Content-Type: application/octet-stream" -X POST --data-binary "@$APK" "$UP")
  URL=$(echo "$RES" | python3 -c 'import sys,json
try: print(json.load(sys.stdin).get("browser_download_url",""))
except: print("")')
  if [ -n "$URL" ]; then
    echo "发布成功：$URL"
  else
    echo "上传失败（可能同名附件已存在）：$RES"
    exit 1
  fi

elif [ "$PLATFORM" = "gitee" ]; then
  REPO="YUN73R/NeoTV"
  API="https://gitee.com/api/v5/repos/$REPO/releases"
  CRED=$(printf "protocol=https\nhost=gitee.com\n\n" | git credential fill 2>/dev/null || true)
  TOKEN=$(echo "$CRED" | grep '^password=' | sed 's/^password=//')
  if [ -z "$TOKEN" ]; then
    echo "错误：未找到 Gitee 凭据"
    exit 1
  fi

  echo "== 查询 Release $TAG =="
  REL=$(curl -sL "$API/tags/$TAG?access_token=$TOKEN")
  RID=$(echo "$REL" | python3 -c 'import sys,json
try: print(json.load(sys.stdin).get("id",""))
except: print("")')
  if [ -z "$RID" ]; then
    echo "== 创建 Release $TAG =="
    BODY=$(python3 -c 'import json,sys,urllib.parse;print("access_token="+urllib.parse.quote(sys.argv[1])+"&tag_name="+urllib.parse.quote(sys.argv[2])+"&name="+urllib.parse.quote("NeoTV "+sys.argv[2])+"&body="+urllib.parse.quote(sys.argv[3]))' "$TOKEN" "$TAG" "$CHANGELOG")
    REL=$(curl -sL -X POST "$API" -d "$BODY")
    RID=$(echo "$REL" | python3 -c 'import sys,json
try: print(json.load(sys.stdin).get("id",""))
except: print("")')
    if [ -z "$RID" ]; then
      echo "创建失败：$REL"
      exit 1
    fi
    echo "Release 创建成功 id=$RID"
  fi

  echo "== 上传 APK =="
  RES=$(curl -sL -F "access_token=$TOKEN" -F "file=@$APK" "https://gitee.com/api/v5/repos/$REPO/releases/$RID/attachments")
  echo "$RES" | python3 -c 'import sys,json
try:
    d=json.load(sys.stdin); print("发布成功："+str(d.get("browser_download_url",d)))
except Exception as e: print("上传结果："+sys.stdin.read())'

else
  echo "用法：$0 github|gitee"
  exit 1
fi

echo ""
echo "提示：发布后把 version.json 的 apkUrl 改成上面的直链，提交推送即可。"
