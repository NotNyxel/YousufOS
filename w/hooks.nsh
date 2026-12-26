; The look of the Windows installer (tauri.conf.json, bundle > windows > nsis).
; The pictures are drawn by scripts/installer-art.py.

!define MUI_BGCOLOR "FFFFFF"
!define MUI_TEXTCOLOR "14161C"

!define MUI_WELCOMEPAGE_TITLE "Welcome to YousufOS"
!define MUI_WELCOMEPAGE_TEXT "Prayer times, the Qur'an, live TV, films and games: a TV screen for the family, on this PC.$\r$\n$\r$\nIt takes about a minute. Your settings stay as they are if you're updating.$\r$\n$\r$\nPress Next to start."
!define MUI_DIRECTORYPAGE_TEXT_TOP "This is a good place for it. Choose another folder only if you need to."
!define MUI_INSTFILESPAGE_COLORS "E8C26A 0B0D12"
!define MUI_INSTFILESPAGE_PROGRESSBAR "smooth"

!define MUI_FINISHPAGE_TITLE "YousufOS is ready"
!define MUI_FINISHPAGE_TITLE_3LINES
!define MUI_FINISHPAGE_TEXT "It fills the screen when it opens. A game controller, a keyboard or your phone all work as the remote.$\r$\n$\r$\nLater versions install themselves from Settings, System, Updates."
!define MUI_FINISHPAGE_RUN_TEXT "Open YousufOS now"

; On screens set to 125 % and more, the larger pictures: the small ones would be blurred.
!define YOS_ART "${__FILEDIR__}"
!define MUI_CUSTOMFUNCTION_GUIINIT YosPictures
!macro YOS_PICTURES
  Push $0
  System::Call 'user32::GetDpiForWindow(p $HWNDPARENT) i.r0'
  ${If} $0 > 96
    File "/oname=$PLUGINSDIR\modern-wizard.bmp" "${YOS_ART}\sidebar@2x.bmp"
    File "/oname=$PLUGINSDIR\modern-header.bmp" "${YOS_ART}\header@2x.bmp"
    SetBrandingImage /IMGID=1046 /RESIZETOFIT "$PLUGINSDIR\modern-header.bmp"
  ${EndIf}
  Pop $0
!macroend
Function YosPictures
  !insertmacro YOS_PICTURES
FunctionEnd
