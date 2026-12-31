# 公開用の鍵を1回だけ作る。パスワードは自分で決めて入力する。
# 鍵は、このフォルダの外（ユーザーフォルダの「毎日英単語_公開用の鍵」）に置く。
param([string]$Dir = (Join-Path $env:USERPROFILE '毎日英単語_公開用の鍵'))
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$key = Join-Path $Dir 'release.jks'
$props = Join-Path $root 'keystore.properties'
if ((Test-Path $key) -or (Test-Path $props)) {
    Write-Host "鍵か keystore.properties がすでにあるので、何もしませんでした。"
    Write-Host "  $key"; Write-Host "  $props"
    exit 1
}
if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) { Write-Host 'keytool が見つかりません。JDK 17 が必要です。'; exit 1 }

function Read-Plain([string]$Message) {
    $s = Read-Host $Message -AsSecureString
    [System.Net.NetworkCredential]::new('', $s).Password
}
$a = Read-Plain '新しいパスワード（英数字と _ - だけ、12文字以上。入力しても表示は * です）'
if ($a -cnotmatch '^[A-Za-z0-9_-]{12,}$') { Write-Host '英数字と _ - だけで、12文字以上にしてください。何も作っていません。'; exit 1 }
$b = Read-Plain 'もう一度同じパスワード'
if ($a -cne $b) { Write-Host '2回の入力が違います。何も作っていません。'; exit 1 }

New-Item -ItemType Directory -Force $Dir | Out-Null
$env:EITANGO_KEY_PASS = $a
try {
    # keytool は進み具合をエラー出力に書くので、終了コードだけで判定する
    $ErrorActionPreference = 'Continue'
    & keytool -genkeypair -keystore $key -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 -validity 10000 `
        -dname 'O=MARUI SYSTEM LIMITED LIABILITY CO., C=JP' -storepass:env EITANGO_KEY_PASS
    $code = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
} finally { Remove-Item Env:EITANGO_KEY_PASS }
if ($code -ne 0 -or -not (Test-Path $key)) { Write-Host '鍵を作れませんでした。'; exit 1 }

# properties ファイルで日本語のパスが化けないように \uXXXX で書く
$path = -join ($key.Replace('\', '/').ToCharArray() | ForEach-Object { if ([int]$_ -gt 126) { '\u{0:x4}' -f [int]$_ } else { $_ } })
[System.IO.File]::WriteAllText($props, "storeFile=$path`nkeyAlias=upload`npassword=$a`n")
Write-Host ''
Write-Host "鍵を作りました: $key"
Write-Host 'この鍵とパスワードを、USBメモリなど別の場所にも必ず保管してください。'
