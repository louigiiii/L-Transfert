Unicode true
Name "L Transfert"
OutFile "L-Transfert-Installateur.exe"
InstallDir "$LOCALAPPDATA\L Transfert"
RequestExecutionLevel user
Page instfiles
UninstPage uninstConfirm
UninstPage instfiles
Section
  SetOutPath $INSTDIR
  File "L-Transfert.exe"
  WriteUninstaller "$INSTDIR\Desinstaller.exe"
  CreateShortcut "$DESKTOP\L Transfert.lnk" "$INSTDIR\L-Transfert.exe"
  CreateShortcut "$SMPROGRAMS\L Transfert.lnk" "$INSTDIR\L-Transfert.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\LTransfert" "DisplayName" "L Transfert"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\LTransfert" "UninstallString" '"$INSTDIR\Desinstaller.exe"'
SectionEnd
Section Uninstall
  Delete "$INSTDIR\L-Transfert.exe"
  Delete "$INSTDIR\Desinstaller.exe"
  RMDir "$INSTDIR"
  Delete "$DESKTOP\L Transfert.lnk"
  Delete "$SMPROGRAMS\L Transfert.lnk"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\LTransfert"
SectionEnd
