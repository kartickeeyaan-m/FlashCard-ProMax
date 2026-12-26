Unicode true
!include "MUI2.nsh"
!include "x64.nsh"
!define PRODUCT "FlashCard ProMax"
!define VERSION "1.0.2"
!define UNINSTKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\FlashCardProMax"
Name "${PRODUCT}"
OutFile "${OUTPUT}"
InstallDir "$LOCALAPPDATA\Programs\FlashCard ProMax"
RequestExecutionLevel user
SetCompressor /SOLID lzma
SetCompressorDictSize 32
ShowInstDetails show
ShowUninstDetails show
BrandingText "FlashCard ProMax"
Icon "flashcard.ico"
UninstallIcon "flashcard.ico"
VIProductVersion "1.0.2.0"
VIAddVersionKey "ProductName" "${PRODUCT}"
VIAddVersionKey "FileDescription" "FlashCard ProMax Windows Setup"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "CompanyName" "Kartickeeyaan M"
VIAddVersionKey "LegalCopyright" "FlashCard ProMax contributors; see included LICENSE"
!define MUI_ABORTWARNING
!define MUI_ICON "flashcard.ico"
!define MUI_UNICON "flashcard.ico"
!define MUI_FINISHPAGE_RUN "$INSTDIR\FlashCard ProMax.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Open FlashCard ProMax"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

Function .onInit
  SetShellVarContext current
  StrCpy $INSTDIR "$LOCALAPPDATA\Programs\FlashCard ProMax"
  ${IfNot} ${RunningX64}
    MessageBox MB_OK|MB_ICONSTOP "This release requires 64-bit Windows 10 or 11."
    Abort
  ${EndIf}
FunctionEnd

Section "Install"
  SetShellVarContext current
  IfFileExists "$INSTDIR\FlashCard ProMax.exe" 0 copyFiles
  ExecWait '"$INSTDIR\FlashCard ProMax.exe" --stop' $0
  StrCmp $0 "0" copyFiles
  MessageBox MB_OK|MB_ICONSTOP "Close the running desktop service in Settings, then try setup again."
  Abort
  copyFiles:
  SetOutPath "$INSTDIR"
  File "${STAGE}/FlashCard ProMax.exe"
  File "flashcard.ico"
  File "${STAGE}/LICENSE.txt"
  File "${STAGE}/WINDOWS-README.txt"
  SetOutPath "$INSTDIR\runtime"
  File "${STAGE}/runtime/node.exe"
  File "${STAGE}/runtime/NODE-LICENSE.txt"
  SetOutPath "$INSTDIR\app"
  File /r "${STAGE}/app/*"
  SetOutPath "$INSTDIR"
  CreateDirectory "$SMPROGRAMS\FlashCard ProMax"
  CreateShortCut "$SMPROGRAMS\FlashCard ProMax\FlashCard ProMax.lnk" "$INSTDIR\FlashCard ProMax.exe" "" "$INSTDIR\flashcard.ico" 0
  CreateShortCut "$DESKTOP\FlashCard ProMax.lnk" "$INSTDIR\FlashCard ProMax.exe" "" "$INSTDIR\flashcard.ico" 0
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortCut "$SMPROGRAMS\FlashCard ProMax\Uninstall.lnk" "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "${UNINSTKEY}" "DisplayName" "${PRODUCT}"
  WriteRegStr HKCU "${UNINSTKEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINSTKEY}" "Publisher" "Kartickeeyaan M"
  WriteRegStr HKCU "${UNINSTKEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTKEY}" "DisplayIcon" "$INSTDIR\flashcard.ico"
  WriteRegStr HKCU "${UNINSTKEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKCU "${UNINSTKEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINSTKEY}" "NoRepair" 1
SectionEnd

Section "Uninstall"
  SetShellVarContext current
  IfFileExists "$INSTDIR\FlashCard ProMax.exe" 0 removeFiles
  ExecWait '"$INSTDIR\FlashCard ProMax.exe" --stop' $0
  StrCmp $0 "0" removeFiles
  MessageBox MB_OK|MB_ICONSTOP "Close the running desktop service in Settings, then try uninstall again."
  Abort
  removeFiles:
  Delete "$DESKTOP\FlashCard ProMax.lnk"
  Delete "$SMPROGRAMS\FlashCard ProMax\FlashCard ProMax.lnk"
  Delete "$SMPROGRAMS\FlashCard ProMax\Uninstall.lnk"
  RMDir "$SMPROGRAMS\FlashCard ProMax"
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\FlashCard ProMax.exe"
  Delete "$INSTDIR\flashcard.ico"
  Delete "$INSTDIR\LICENSE.txt"
  Delete "$INSTDIR\WINDOWS-README.txt"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${UNINSTKEY}"
  ; Intentionally retain $LOCALAPPDATA\FlashCard ProMax\data.
SectionEnd
