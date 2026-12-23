; The setup for Windows, made with Inno Setup 6.7 (./gradlew :desktop:packageSetup). One page, no administrator, and Lifora opens at the end.
; It holds the same program as the .msi. The person's data is in %LOCALAPPDATA%\LiforaData, which neither an update nor an uninstall touches.
#ifndef Version
  #define Version "0.0.0"
#endif
#ifndef Program
  #define Program "..\build\compose\binaries\main\app\Lifora"
#endif

[Setup]
; never change: it is how Windows knows a new version replaces the old one
AppId={{3C1B0C5E-9C0B-4C5B-8C44-6C1D5B0E9A27}
AppName=Lifora
AppVersion={#Version}
AppVerName=Lifora {#Version}
AppPublisher=Lifora
AppComments=Tasks, money, habits and renewals in one place
VersionInfoVersion={#Version}
VersionInfoDescription=Lifora setup
DefaultDirName={localappdata}\Programs\Lifora
PrivilegesRequired=lowest
MinVersion=10.0.17763
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
UninstallDisplayIcon={app}\Lifora.exe
UninstallDisplayName=Lifora
SetupIconFile=..\icons\lifora.ico
OutputBaseFilename=Lifora-{#Version}-setup
Compression=lzma2/ultra64
SolidCompression=yes
LZMAUseSeparateProcess=yes
; the program starts quickly only while its files keep their exact dates (JarTimes.kt)
TimeStampsInUTC=yes
; QuitLifora below does it, and knows how Lifora wants to be asked
CloseApplications=no
ShowLanguageDialog=no
DisableWelcomePage=yes
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
DisableFinishedPage=yes
WizardStyle=modern dark includetitlebar hidebevels
WizardBackColor=#151517
WizardBackImageFile=back.png
WizardSmallImageFile=logo.png
WizardImageFile=

[Messages]
SetupAppTitle=Lifora setup
SetupWindowTitle=Lifora setup
UninstallAppTitle=Remove Lifora
UninstallAppFullTitle=Remove Lifora
ConfirmUninstall=Remove Lifora from this computer?
UninstalledAll=Lifora was removed.
WizardPreparing=One moment
StatusExtractFiles=Copying Lifora
PreparingDesc=An open Lifora is saved and closed first.
WizardInstalling=One moment
ExitSetupTitle=Leave the setup
ExitSetupMessage=Lifora is not installed yet. Leave the setup?

[InstallDelete]
; files of the version before, which the new one may not have any more
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#Program}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Lifora"; Filename: "{app}\Lifora.exe"; Comment: "Tasks, money, habits and renewals in one place"
Name: "{autodesktop}\Lifora"; Filename: "{app}\Lifora.exe"; Comment: "Tasks, money, habits and renewals in one place"; Check: WantsDesktop

[Registry]
; the same entry as Settings, General in the app (Startup.kt)
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "Lifora"; ValueData: """{app}\Lifora.exe"" --quiet"; Check: WantsStart

[Run]
Filename: "{app}\Lifora.exe"; Flags: nowait; Check: OpensAtEnd

[Code]
const
  RunKey = 'Software\Microsoft\Windows\CurrentVersion\Run';
  { the upgrade code of the .msi (build.gradle.kts), which was the only setup up to 1.1.0 }
  MsiFamily = '{7B1F7A52-52C7-4F0E-9D3B-2F5C2F0A9C41}';

var
  Page: TWizardPage;
  Desktop, Start: TNewCheckBox;
  Place: TNewStaticText;
  OldMsi, OldVersion: String;

function MsiEnumRelatedProducts(Family: String; Reserved, Index: DWORD; Product: String): UINT; external 'MsiEnumRelatedProductsW@msi.dll stdcall setuponly delayload';
function MsiGetProductInfo(Product, Name, Value: String; var Size: DWORD): UINT; external 'MsiGetProductInfoW@msi.dll stdcall setuponly delayload';

{ What is installed already: by this setup, or by the .msi. }
procedure FindOld;
var Code, V: String; N: DWORD;
begin
  if RegQueryStringValue(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Uninstall\{3C1B0C5E-9C0B-4C5B-8C44-6C1D5B0E9A27}_is1', 'DisplayVersion', V) then OldVersion := V;
  try
    Code := StringOfChar(' ', 39);
    if MsiEnumRelatedProducts(MsiFamily, 0, 0, Code) = 0 then begin
      OldMsi := Copy(Code, 1, 38);
      N := 64; V := StringOfChar(' ', 64);
      if (OldVersion = '') and (MsiGetProductInfo(OldMsi, 'VersionString', V, N) = 0) then OldVersion := Copy(V, 1, N);
    end;
  except
    Log('msi.dll: ' + GetExceptionMessage);
  end;
end;

function Updating: Boolean;
begin Result := (OldVersion <> '') or (OldMsi <> ''); end;

function WantsDesktop: Boolean; begin Result := Desktop.Checked; end;
function WantsStart: Boolean; begin Result := Start.Checked; end;
function OpensAtEnd: Boolean; begin Result := not WizardSilent or (ExpandConstant('{param:open|0}') = '1'); end;

procedure ShowPlace;
begin
  Place.Caption := 'In ' + WizardDirValue + '. No administrator is needed.';
end;

procedure ChangePlace(Sender: TObject; const Link: String; LinkType: TSysLinkType);
var Dir: String;
begin
  Dir := ExtractFileDir(WizardDirValue);
  if BrowseForFolder('Lifora gets a folder of its own inside the one you choose.', Dir, True) then begin
    WizardForm.DirEdit.Text := AddBackslash(Dir) + 'Lifora';
    ShowPlace;
  end;
end;

function Tick(Top: Integer; Text, Note: String; On: Boolean): TNewCheckBox;
var T: TNewStaticText;
begin
  Result := TNewCheckBox.Create(Page);
  Result.Parent := Page.Surface;
  Result.SetBounds(0, Top, Page.SurfaceWidth, ScaleY(20));
  Result.Caption := Text;
  Result.Checked := On;
  T := TNewStaticText.Create(Page);
  T.Parent := Page.Surface;
  T.AutoSize := False; T.WordWrap := True;
  T.SetBounds(ScaleX(19), Top + ScaleY(21), Page.SurfaceWidth - ScaleX(19), ScaleY(18));
  T.StyleElements := T.StyleElements - [seFont];
  T.Font.Color := $A3A09D;
  T.Caption := Note;
end;

{ A larger top: the logo, and the title in the size of the app's own page titles beside it. }
procedure Header;
var Left, More, X: Integer;
begin
  Left := WizardForm.InnerNotebook.Left;
  More := ScaleY(100) - WizardForm.MainPanel.Height;
  WizardForm.MainPanel.Height := WizardForm.MainPanel.Height + More;
  WizardForm.InnerNotebook.Top := WizardForm.InnerNotebook.Top + More;
  WizardForm.InnerNotebook.Height := WizardForm.InnerNotebook.Height - More;
  WizardForm.WizardSmallBitmapImage.SetBounds(Left, ScaleY(28), ScaleX(56), ScaleY(56));
  X := Left + ScaleX(72);
  WizardForm.PageNameLabel.Font.Size := 15;
  WizardForm.PageNameLabel.Font.Style := [];
  WizardForm.PageNameLabel.Font.Name := 'Segoe UI Semibold';
  WizardForm.PageNameLabel.SetBounds(X, ScaleY(30), WizardForm.MainPanel.Width - X - Left, ScaleY(30));
  WizardForm.PageDescriptionLabel.StyleElements := WizardForm.PageDescriptionLabel.StyleElements - [seFont];
  WizardForm.PageDescriptionLabel.Font.Color := $A3A09D;
  WizardForm.PageDescriptionLabel.SetBounds(X, ScaleY(61), WizardForm.MainPanel.Width - X - Left, ScaleY(20));
end;

procedure InitializeWizard;
var Link: TNewLinkLabel; Title, Text: String;
begin
  FindOld;
  Header;
  if Updating then begin
    if (OldVersion <> '') and (CompareText(OldVersion, '{#Version}') <> 0) then Title := 'Update Lifora to {#Version}' else Title := 'Install Lifora {#Version} again';
    Text := 'Your tasks, money and settings stay as they are.';
  end else begin
    Title := 'Install Lifora';
    Text := 'Tasks, money, habits and renewals in one place.';
  end;
  Page := CreateCustomPage(wpWelcome, Title, Text);
  Desktop := Tick(ScaleY(20), 'Put Lifora on the desktop', 'It is in the Start menu in any case.', not Updating or FileExists(ExpandConstant('{autodesktop}\Lifora.lnk')));
  Start := Tick(ScaleY(74), 'Start Lifora with Windows', 'It waits beside the clock, so reminders come on time.', RegValueExists(HKCU, RunKey, 'Lifora'));
  Place := TNewStaticText.Create(Page);
  Place.Parent := Page.Surface;
  Place.AutoSize := False; Place.WordWrap := True;
  Place.SetBounds(0, Page.SurfaceHeight - ScaleY(44), Page.SurfaceWidth, ScaleY(18));
  Place.StyleElements := Place.StyleElements - [seFont];
  Place.Font.Color := $A3A09D;
  ShowPlace;
  if not Updating then begin
    Link := TNewLinkLabel.Create(Page);
    Link.Parent := Page.Surface;
    Link.SetBounds(0, Page.SurfaceHeight - ScaleY(22), ScaleX(200), ScaleY(18));
    Link.Caption := '<a>Choose another folder</a>';
    Link.OnLinkClick := @ChangePlace;
  end;
end;

procedure CurPageChanged(Id: Integer);
begin
  if Id = Page.ID then begin
    if Updating then WizardForm.NextButton.Caption := '&Update' else WizardForm.NextButton.Caption := '&Install';
    WizardForm.ActiveControl := WizardForm.NextButton;
  end;
  if Id = wpInstalling then begin
    WizardForm.FilenameLabel.Visible := False;
    WizardForm.ProgressGauge.Height := ScaleY(8);
    WizardForm.PageDescriptionLabel.Caption := 'Lifora opens by itself when it is ready.';
  end;
end;

{ Asks a running Lifora to save and end. Versions up to 1.1.0 cannot be asked: they save every change at once, so ending them is safe. }
procedure QuitLifora(Dir: String);
var Code: Integer;
begin
  if (Dir <> '') and FileExists(AddBackslash(Dir) + 'app\quits.txt') then
    Exec(AddBackslash(Dir) + 'Lifora.exe', '--quit', '', SW_HIDE, ewWaitUntilTerminated, Code);
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/F /IM Lifora.exe', '', SW_HIDE, ewWaitUntilTerminated, Code);
  if Code = 0 then Sleep(700);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var Code: Integer;
begin
  Result := '';
  WizardForm.StatusLabel.Caption := 'Closing Lifora';
  QuitLifora(WizardDirValue);
  if OldMsi <> '' then begin
    { its own start with Windows and its shortcuts go; ours come after }
    if not Exec(ExpandConstant('{sys}\msiexec.exe'), '/x ' + OldMsi + ' /qn /norestart', '', SW_HIDE, ewWaitUntilTerminated, Code) or ((Code <> 0) and (Code <> 1605) and (Code <> 3010)) then
      Result := 'The version before could not be removed (' + IntToStr(Code) + '). Remove Lifora in the Windows settings under Apps, then start this setup again. Your data stays.';
  end;
end;

procedure CurStepChanged(Step: TSetupStep);
begin
  { unticked: not again from the time before }
  if Step = ssPostInstall then begin
    if not Desktop.Checked then DeleteFile(ExpandConstant('{autodesktop}\Lifora.lnk'));
    if not Start.Checked then RegDeleteValue(HKCU, RunKey, 'Lifora');
  end;
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
var Data: String;
begin
  if Step = usUninstall then QuitLifora(ExpandConstant('{app}'));
  if Step = usPostUninstall then begin
    RegDeleteValue(HKCU, RunKey, 'Lifora');
    Data := ExpandConstant('{localappdata}\LiforaData');
    if not UninstallSilent and DirExists(Data) then
      if TaskDialogMsgBox('Keep your data on this computer?', 'Your tasks, money and settings are still here, and Lifora finds them when you install it again. What is in your Google Drive stays there either way.',
        mbConfirmation, MB_YESNO, ['Keep my data', 'Delete my data from this computer'], 0) = IDNO then
        DelTree(Data, True, True, True);
  end;
end;
