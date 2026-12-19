'use strict';
const fs=require('node:fs'),path=require('node:path');
const {spawnSync}=require('node:child_process');
if(!/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.]ngrok-free[.](dev|app)$/.test(process.env.VNPAY_NGROK_DOMAIN||'')){
 console.error('Set VNPAY_NGROK_DOMAIN to your assigned ngrok hostname first.');
 process.exit(1);
}
const root=path.resolve(__dirname,'../..'),runDir=path.join(root,'.local/vnpay-sandbox');
fs.mkdirSync(runDir,{recursive:true});
const dialogFile=path.join(runDir,'static-config-dialog.json');
if(fs.existsSync(dialogFile)){
 const previous=JSON.parse(fs.readFileSync(dialogFile,'utf8').replace(/^\uFEFF/,''));
 if(previous.phase==='Ready'&&previous.pid){
  try{process.kill(previous.pid,0);console.log('Local token dialog is already open.');process.exit(0);}catch{}
 }
}
const code=String.raw`
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Security
$probeBytes=[Text.Encoding]::UTF8.GetBytes('local-encryption-self-check')
$probeEncrypted=[Security.Cryptography.ProtectedData]::Protect($probeBytes,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
$probeRestored=[Security.Cryptography.ProtectedData]::Unprotect($probeEncrypted,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
if([Text.Encoding]::UTF8.GetString($probeRestored) -ne 'local-encryption-self-check'){throw 'Local encryption self-check failed'}
[Array]::Clear($probeBytes,0,$probeBytes.Length);[Array]::Clear($probeRestored,0,$probeRestored.Length)
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[Windows.Forms.Application]::EnableVisualStyles()
$dir=Join-Path $env:VNPAY_STATIC_PROJECT '.local/vnpay-sandbox'
$dialogFile=Join-Path $dir 'static-config-dialog.json'
function State([string]$phase){[IO.File]::WriteAllText($dialogFile,(@{pid=$PID;phase=$phase;updatedAt=(Get-Date).ToUniversalTime().ToString('o')}|ConvertTo-Json))}
$form=New-Object Windows.Forms.Form
$form.Text='ngrok Sandbox - Authtoken'
$form.Size=New-Object Drawing.Size(650,330)
$form.StartPosition='CenterScreen'
$form.TopMost=$true
$form.Font=New-Object Drawing.Font('Segoe UI',10)
$label=New-Object Windows.Forms.Label
$label.Location=New-Object Drawing.Point(20,18);$label.Size=New-Object Drawing.Size(600,65)
$label.Text="Domain: $env:VNPAY_NGROK_DOMAIN\r\nPaste ngrok Authtoken below (NOT VNPay Hash Secret).\r\nStored encrypted for this Windows user only."
$label.Text=$label.Text.Replace('\r\n',[Environment]::NewLine)
$form.Controls.Add($label)
$tokenBox=New-Object Windows.Forms.TextBox
$tokenBox.Location=New-Object Drawing.Point(20,95);$tokenBox.Size=New-Object Drawing.Size(590,30)
$tokenBox.UseSystemPasswordChar=$true;$tokenBox.MaxLength=1024
$form.Controls.Add($tokenBox)
$status=New-Object Windows.Forms.Label
$status.Location=New-Object Drawing.Point(20,140);$status.Size=New-Object Drawing.Size(590,60)
$status.Text='Only ngrok token is saved. VNPay merchant and paid transactions are preserved.'
$form.Controls.Add($status)
$save=New-Object Windows.Forms.Button
$save.Location=New-Object Drawing.Point(20,215);$save.Size=New-Object Drawing.Size(280,38)
$save.Text='Save encrypted Authtoken'
$form.Controls.Add($save)
$cancel=New-Object Windows.Forms.Button
$cancel.Location=New-Object Drawing.Point(330,215);$cancel.Size=New-Object Drawing.Size(280,38)
$cancel.Text='Cancel';$cancel.Add_Click({$form.Close()});$form.Controls.Add($cancel)
$script:saved=$false
$save.Add_Click({
 try{
  $plain=$tokenBox.Text.Trim()
  if($plain.Length -lt 10 -or $plain -notmatch '^[A-Za-z0-9_-]+$'){$status.Text='Paste the raw ngrok Authtoken only, without quotes or spaces.';$plain=$null;return}
  $bytes=[Text.Encoding]::UTF8.GetBytes($plain)
  $plain=$null;$tokenBox.Clear()
  try{$cipher=[Security.Cryptography.ProtectedData]::Protect($bytes,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser);[IO.File]::WriteAllText((Join-Path $dir 'ngrok-token.dpapi'),('DPAPIv1:'+[Convert]::ToBase64String($cipher)))}finally{[Array]::Clear($bytes,0,$bytes.Length);$cipher=$null}
  $config=@{provider='ngrok';domain=$env:VNPAY_NGROK_DOMAIN;database='HTTTBENHVIEN_SPRING_TEST';gatewayPort=18082;backendPort=18081}
  [IO.File]::WriteAllText((Join-Path $dir 'static-tunnel.json'),($config|ConvertTo-Json))
  $script:saved=$true;State 'Saved';$form.Close()
 }catch{$tokenBox.Clear();$plain=$null;[IO.File]::WriteAllText((Join-Path $env:VNPAY_STATIC_PROJECT '.local/vnpay-sandbox/static-config-save-error.json'),(@{type=$_.Exception.GetType().FullName;reason=$_.CategoryInfo.Reason;line=$_.InvocationInfo.ScriptLineNumber}|ConvertTo-Json));$status.Text='Could not save token. No token is included in logs or chat.'}
})
$form.AcceptButton=$save
$form.Add_Shown({State 'Ready';$form.Activate();$tokenBox.Focus()})
$form.Add_FormClosed({$tokenBox.Clear();if(-not $script:saved){State 'Cancelled'}})
try{[Windows.Forms.Application]::Run($form)}catch{State 'Failed';exit 1}
`;
const guarded="try {\n"+code+"\n} catch { [IO.File]::WriteAllText((Join-Path $env:VNPAY_STATIC_PROJECT '.local/vnpay-sandbox/static-config-dialog-error.txt'), $_.Exception.GetType().FullName + ': ' + $_.Exception.Message); exit 1 }";
const bootstrap="$ErrorActionPreference='Stop'; $p=Start-Process -FilePath powershell.exe -ArgumentList @('-NoProfile','-STA','-EncodedCommand',$env:VNPAY_STATIC_DIALOG_CODE) -WindowStyle Normal -WorkingDirectory $env:VNPAY_STATIC_PROJECT -PassThru; Write-Output $p.Id";
const result=spawnSync('powershell.exe',['-NoProfile','-EncodedCommand',Buffer.from(bootstrap,'utf16le').toString('base64')],{
 cwd:root,windowsHide:true,encoding:'utf8',env:{...process.env,VNPAY_STATIC_PROJECT:root,VNPAY_STATIC_DIALOG_CODE:Buffer.from(guarded,'utf16le').toString('base64')}
});
if(result.status!==0){console.error('Could not launch local ngrok token dialog.');process.exitCode=1;}
else console.log('Started local masked ngrok token dialog process.');
