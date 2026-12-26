# Run on Windows with Node.js 24+, Go 1.25.5 and NSIS 3.x installed.
# No signing credentials or personal data are collected by this build.
param([string]$Output = (Join-Path $PSScriptRoot 'build\FlashCard-ProMax-Windows-Setup-1.0.2.exe'),
      [string]$MakeNSIS = "${env:ProgramFiles(x86)}\NSIS\makensis.exe")
$ErrorActionPreference = "Stop"
$Desktop = Split-Path -Parent $PSScriptRoot
$Stage = Join-Path ([IO.Path]::GetTempPath()) ("FlashCardProMax-" + [guid]::NewGuid().ToString("N"))
try {
  New-Item -ItemType Directory -Force "$Stage\app","$Stage\runtime" | Out-Null
  Push-Location $Desktop
  try {
    & npm.cmd ci; if ($LASTEXITCODE -ne 0) { throw 'npm ci failed' }
    & npm.cmd test; if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
    foreach ($f in @('server.mjs','daily-backups.mjs','japanese.mjs','library.mjs','zip.mjs','study-options.mjs','package.json','package-lock.json','LICENSE','THIRD_PARTY_NOTICES.md','PRIVACY.md','public','dictionary','licenses','node_modules')) {
      Copy-Item -LiteralPath $f -Destination "$Stage\app" -Recurse
    }
  } finally { Pop-Location }
  Copy-Item "$Desktop\LICENSE" "$Stage\LICENSE.txt"
  Copy-Item "$Desktop\README.md" "$Stage\WINDOWS-README.txt"
  Invoke-WebRequest -Uri 'https://nodejs.org/dist/v24.24.0/win-x64/node.exe' -OutFile "$Stage\runtime\node.exe"
  if ((Get-FileHash "$Stage\runtime\node.exe" -Algorithm SHA256).Hash.ToLowerInvariant() -ne '48d1892809ac34d21aed7b21b3fbf6d6a4273b34a6637215e02f2d8fcefcb38e') { throw 'Node runtime hash mismatch' }
  Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/nodejs/node/v24.24.0/LICENSE' -OutFile "$Stage\runtime\NODE-LICENSE.txt"
  $env:GOOS='windows'; $env:GOARCH='amd64'; $env:CGO_ENABLED='0'; $env:GOTOOLCHAIN='local'
  Push-Location "$PSScriptRoot\launcher"
  try { & go build -buildvcs=false -trimpath '-ldflags=-s -w -H=windowsgui' -o "$Stage\FlashCard ProMax.exe" .; if ($LASTEXITCODE -ne 0) { throw 'Launcher build failed' } } finally { Pop-Location }
  $GoRoot = (& go env GOROOT).Trim()
  Copy-Item "$GoRoot\LICENSE" "$Stage\app\licenses\GO-LICENSE.txt"
  $NSISRoot = Split-Path -Parent $MakeNSIS
  Copy-Item "$NSISRoot\COPYING" "$Stage\app\licenses\NSIS-COPYING.txt"
  $Output = [IO.Path]::GetFullPath($Output)
  New-Item -ItemType Directory -Force (Split-Path -Parent $Output) | Out-Null
  Push-Location $PSScriptRoot
  try { & $MakeNSIS /V3 "/DSTAGE=$Stage" "/DOUTPUT=$Output" installer.nsi; if ($LASTEXITCODE -ne 0) { throw 'NSIS failed' } } finally { Pop-Location }
  Get-FileHash -Algorithm SHA256 $Output
} finally { Remove-Item -LiteralPath $Stage -Recurse -Force -ErrorAction SilentlyContinue }
