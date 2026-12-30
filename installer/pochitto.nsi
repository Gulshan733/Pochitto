; Builds Pochitto-Setup.exe. Run through build-installer.sh.
Unicode true
!include "MUI2.nsh"
Name "Pochitto"
OutFile "..\dist\Pochitto-Setup.exe"
InstallDir "$PROGRAMFILES64\Pochitto"
RequestExecutionLevel admin
SetCompressor /SOLID lzma

!define MUI_ICON "pochitto.ico"
!define MUI_UNICON "pochitto.ico"
!define APPKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pochitto"
!define RUNKEY "Software\Microsoft\Windows\CurrentVersion\Run"
!define ARGS '--enable-native-access=ALL-UNNAMED -jar "$INSTDIR\pochitto.jar"'

!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_TEXT "Open Pochitto now"
!define MUI_FINISHPAGE_RUN_FUNCTION Launch
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

; Started through Explorer so Pochitto does not inherit the installer's administrator rights.
Function Launch
  Exec '"$WINDIR\explorer.exe" "$SMPROGRAMS\Pochitto.lnk"'
FunctionEnd

; Win32_Process, not Get-Process: this installer is 32-bit, and 32-bit PowerShell
; cannot read the path of a 64-bit process, so it would find nothing to stop.
!macro StopRunning
  nsExec::Exec `powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $$_.ExecutablePath -eq '$INSTDIR\runtime\bin\javaw.exe' } | ForEach-Object { Stop-Process -Id $$_.ProcessId -Force; Wait-Process -Id $$_.ProcessId -Timeout 10 -ErrorAction SilentlyContinue }"`
  Pop $0
!macroend

Section "Pochitto" SecMain
  SectionIn RO
  !insertmacro StopRunning
  ; The app was called PocketDeck before 0.4.0: remove that install. Buttons are copied over on first start.
  IfFileExists "$PROGRAMFILES64\PocketDeck\uninstall.exe" 0 no_old
    ExecWait '"$PROGRAMFILES64\PocketDeck\uninstall.exe" /S _?=$PROGRAMFILES64\PocketDeck'
    Delete "$PROGRAMFILES64\PocketDeck\uninstall.exe"
    RMDir "$PROGRAMFILES64\PocketDeck"
  no_old:
  SetOutPath "$INSTDIR"
  File "..\dist\pochitto.jar"
  File "..\dist\Pochitto.apk"
  File "pochitto.ico"
  File /r "${RUNTIME}"
  WriteUninstaller "$INSTDIR\uninstall.exe"
  SetShellVarContext all
  CreateShortcut "$SMPROGRAMS\Pochitto.lnk" "$INSTDIR\runtime\bin\javaw.exe" '${ARGS}' "$INSTDIR\pochitto.ico"
  WriteRegStr HKLM "${APPKEY}" "DisplayName" "Pochitto"
  WriteRegStr HKLM "${APPKEY}" "DisplayIcon" "$INSTDIR\pochitto.ico"
  WriteRegStr HKLM "${APPKEY}" "DisplayVersion" "0.4.0"
  WriteRegStr HKLM "${APPKEY}" "UninstallString" '"$INSTDIR\uninstall.exe"'
  ; Phones on private networks only. Clearing first also removes any block left by a cancelled prompt.
  nsExec::Exec 'netsh advfirewall firewall delete rule name=all program="$INSTDIR\runtime\bin\javaw.exe"'
  Pop $0
  nsExec::Exec 'netsh advfirewall firewall add rule name="Pochitto" dir=in action=allow program="$INSTDIR\runtime\bin\javaw.exe" profile=private'
  Pop $0
SectionEnd

Section "Desktop shortcut" SecDesktop
  SetShellVarContext all
  CreateShortcut "$DESKTOP\Pochitto.lnk" "$INSTDIR\runtime\bin\javaw.exe" '${ARGS}' "$INSTDIR\pochitto.ico"
SectionEnd

Section "Start with Windows" SecStartup
  WriteRegStr HKCU "${RUNKEY}" "Pochitto" '"$INSTDIR\runtime\bin\javaw.exe" ${ARGS} --background'
SectionEnd

Section "Uninstall"
  !insertmacro StopRunning
  nsExec::Exec 'netsh advfirewall firewall delete rule name=all program="$INSTDIR\runtime\bin\javaw.exe"'
  Pop $0
  DeleteRegValue HKCU "${RUNKEY}" "Pochitto"
  DeleteRegKey HKLM "${APPKEY}"
  SetShellVarContext all
  Delete "$SMPROGRAMS\Pochitto.lnk"
  Delete "$DESKTOP\Pochitto.lnk"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\pochitto.jar"
  Delete "$INSTDIR\Pochitto.apk"
  Delete "$INSTDIR\pochitto.ico"
  Delete "$INSTDIR\uninstall.exe"
  RMDir "$INSTDIR"
  ; Buttons and paired phones in %APPDATA%\Pochitto are kept.
SectionEnd
