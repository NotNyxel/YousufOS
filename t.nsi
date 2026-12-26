Unicode true
ManifestDPIAware true
ManifestDPIAwareness PerMonitorV2
!include MUI2.nsh
!include "w/hooks.nsh"
Name "YousufOS"
BrandingText "YousufOS"
OutFile "${OUT}"
InstallDir "$LOCALAPPDATA\YousufOS"
RequestExecutionLevel user
!define MUI_ICON "w/icon.ico"
!define MUI_WELCOMEFINISHPAGE_BITMAP "w/sidebar.bmp"
!define MUI_HEADERIMAGE
!define MUI_HEADERIMAGE_BITMAP "w/header.bmp"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_NOAUTOCLOSE
!define MUI_FINISHPAGE_SHOWREADME
!define MUI_FINISHPAGE_SHOWREADME_TEXT "Create desktop shortcut"
!define MUI_FINISHPAGE_SHOWREADME_FUNCTION D
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_FUNCTION D
!insertmacro MUI_PAGE_FINISH
Function D
FunctionEnd
!insertmacro MUI_LANGUAGE "English"
Section
  SetOutPath $INSTDIR
  File /oname=a.ico "w/icon.ico"
SectionEnd
