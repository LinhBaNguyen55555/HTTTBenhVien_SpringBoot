param(
 [ValidateSet('Configure','Start','Stop','Check','InstallStartup','RemoveStartup')][string]$Mode='Start',
 [switch]$WithPaymentCredentials
)
$ErrorActionPreference='Stop'
$ProgressPreference='SilentlyContinue'
$toolRoot=if($PSScriptRoot){$PSScriptRoot}else{$env:VNPAY_STATIC_SCRIPT_ROOT}
$scriptFile=Join-Path $toolRoot 'static-tunnel.ps1'
$project=[IO.Path]::GetFullPath((Join-Path $toolRoot '../..'))
$runDir=Join-Path $project '.local/vnpay-sandbox'
$configFile=Join-Path $runDir 'static-tunnel.json'
$tokenFile=Join-Path $runDir 'ngrok-token.dpapi'
$stateFile=Join-Path $runDir 'static-tunnel-state.json'
$agentConfig=Join-Path $runDir 'ngrok-agent.yml'
$ngrok=Join-Path $project '.local/bin/ngrok-portable/ngrok.exe'
$taskName='VNPAY-Sandbox-Static-Tunnel'
[void][IO.Directory]::CreateDirectory($runDir)
function Save-Json($value,[string]$file){[IO.File]::WriteAllText($file,($value|ConvertTo-Json -Depth 8))}
function Read-Json([string]$file){Get-Content -LiteralPath $file -Raw|ConvertFrom-Json}
function Assert-Domain([string]$domain){
 if($domain -notmatch '^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.ngrok-free\.(app|dev)$'){throw 'Use the exact free dev hostname assigned in dashboard.ngrok.com/domains (no https or path).'}
}
function Request([string]$url){
 Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 15 -MaximumRedirection 0 -Headers @{'User-Agent'='VNPAY-Sandbox-Check/1.0'}
}
function Assert-Backend($p){
 if($null -eq $p -or $p.Name -ne 'java.exe' -or
  $p.CommandLine -notlike '*--server.port=18081*' -or
  $p.CommandLine -notlike '*--server.address=127.0.0.1*' -or
  $p.CommandLine -notlike '*databaseName=HTTTBENHVIEN_SPRING_TEST;*' -or
  $p.CommandLine -notlike '*--spring.profiles.active=vnpay-sandbox*' -or
  -not $p.CommandLine.Contains((Join-Path $project 'target/htttbenhvien-0.0.1-SNAPSHOT.jar'))){throw 'Backend identity is not the isolated Sandbox test application.'}
}
function Listener([int]$port){
 $connections=@(Get-NetTCPConnection -State Listen -ErrorAction Stop|Where-Object LocalPort -eq $port)
 if($connections.Count -eq 0){return $null}
 if(@($connections|Where-Object LocalAddress -ne '127.0.0.1').Count -gt 0){throw "Port $port must listen only on 127.0.0.1."}
 $owners=@($connections.OwningProcess|Select-Object -Unique)
 if($owners.Count -ne 1){throw "Ambiguous owner of port $port."}
 Get-CimInstance Win32_Process -Filter "ProcessId=$($owners[0])"
}
function Launch([string]$file,[string]$arguments,[hashtable]$extraEnv=@{}){
 $info=New-Object Diagnostics.ProcessStartInfo
 $info.FileName=$file;$info.Arguments=$arguments;$info.WorkingDirectory=$project
 $info.UseShellExecute=$false;$info.CreateNoWindow=$true;$info.WindowStyle='Hidden'
 # Children never inherit application DB overrides or unrelated credentials.
 foreach($key in @($info.EnvironmentVariables.Keys)){
  if($key -match '^(VNPAY|NGROK|DB_|SPRING_|SERVER_PORT$|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$)'){$info.EnvironmentVariables.Remove($key)}
 }
 foreach($key in $extraEnv.Keys){$info.EnvironmentVariables[$key]=$extraEnv[$key]}
 try{[Diagnostics.Process]::Start($info)}finally{foreach($key in $extraEnv.Keys){$info.EnvironmentVariables.Remove($key)}}
}
function Check-Gateway{
 $g=Listener 18082
 if($null -eq $g -or $g.Name -ne 'node.exe' -or -not $g.CommandLine.Contains((Join-Path $toolRoot 'gateway.cjs'))){throw 'Gateway identity mismatch.'}
 if((Request 'http://127.0.0.1:18082/').StatusCode -ne 200){throw 'Test landing page is not ready.'}
 foreach($path in @('/Admin/Account/Login','/Admin/CashierWorkspace/PaymentNotificationVnpay','/test-db')){
  try{$null=Request ('http://127.0.0.1:18082'+$path);throw "Public route unexpectedly exposed: $path"}
  catch{if($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404){throw}}
 }
}
if($Mode -eq 'Configure'){
 $domain=(Read-Host 'Dev domain from dashboard.ngrok.com/domains (hostname only)').Trim().ToLowerInvariant()
 Assert-Domain $domain
 $token=Read-Host 'ngrok AUTHTOKEN (masked; do not enter VNPay secret)' -AsSecureString
 if($token.Length -lt 10){throw 'Authtoken is empty or too short.'}
 try{
  # Windows DPAPI: only this Windows user can decrypt after reboot.
  Add-Type -AssemblyName System.Security
  $setupPtr=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($token)
  try{
   $setupBytes=[Text.Encoding]::UTF8.GetBytes([Runtime.InteropServices.Marshal]::PtrToStringBSTR($setupPtr))
   $encrypted=[Security.Cryptography.ProtectedData]::Protect($setupBytes,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
   [IO.File]::WriteAllText($tokenFile,('DPAPIv1:'+[Convert]::ToBase64String($encrypted)))
  }finally{[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($setupPtr);if($setupBytes){[Array]::Clear($setupBytes,0,$setupBytes.Length)}}
  Save-Json @{provider='ngrok';domain=$domain;database='HTTTBENHVIEN_SPRING_TEST';gatewayPort=18082;backendPort=18081} $configFile
 }finally{$token.Dispose();$encrypted=$null}
 Write-Output "Saved encrypted ngrok credentials. Website: https://$domain/  IPN: https://$domain/vnpay/ipn"
 Write-Output 'Merchant VNPay has NOT been changed. Run this script with -Mode Start.'
 return
}
if($Mode -in @('InstallStartup','RemoveStartup')){
 if($Mode -eq 'RemoveStartup'){Unregister-ScheduledTask -TaskName $taskName -Confirm:$false;return}
 if(-not (Test-Path -LiteralPath $configFile)){throw 'Configure the dev domain first.'}
 if(-not (Test-Path -LiteralPath $stateFile)){throw 'Run Start and verify HTTPS before installing startup.'}
 $verifiedState=Read-Json $stateFile
 $startupConfig=Read-Json $configFile
 if(-not $verifiedState.verified -or $verifiedState.domain -ne $startupConfig.domain){throw 'Run Start and verify the configured hostname first.'}
 $who=[Security.Principal.WindowsIdentity]::GetCurrent().Name
 $startupCommand="& '"+$env:VNPAY_STATIC_NODE.Replace("'","''")+"' '"+(Join-Path $toolRoot 'static-tunnel.cjs').Replace("'","''")+"' Start; exit `$LASTEXITCODE"
 $encodedStartup=[Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($startupCommand))
 $action=New-ScheduledTaskAction -Execute 'powershell.exe' -Argument ('-NoProfile -WindowStyle Hidden -EncodedCommand '+$encodedStartup) -WorkingDirectory $project
 $trigger=New-ScheduledTaskTrigger -AtLogOn -User $who
 $principal=New-ScheduledTaskPrincipal -UserId $who -LogonType Interactive -RunLevel Limited
 $settings=New-ScheduledTaskSettingsSet -StartWhenAvailable -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1) -ExecutionTimeLimit ([TimeSpan]::Zero) -MultipleInstances IgnoreNew
 $null=Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force
 Write-Output 'Installed: starts after this Windows user logs in. No VNPay keys are stored.'
 return
}
if($Mode -eq 'Stop'){
 if(-not (Test-Path -LiteralPath $stateFile)){return}
 $s=Read-Json $stateFile
 $p=Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$s.ngrokPid)"
 if($p){if($p.ExecutablePath -ne $ngrok -or -not $p.CommandLine.Contains('--config="'+$agentConfig+'"')){throw 'Refusing to stop an unrecognized process.'};Stop-Process -Id $p.ProcessId}
 Write-Output 'Stopped only the static ngrok tunnel; backend, gateway and existing Quick Tunnel were preserved.'
 return
}
if($Mode -eq 'Check'){
 Assert-Backend (Listener 18081)
 Check-Gateway
 Write-Output 'Local isolation verified: test backend, loopback listeners, landing page and blocked admin routes.'
 return
}
if(-not (Test-Path -LiteralPath $configFile) -or -not (Test-Path -LiteralPath $tokenFile)){throw 'Run -Mode Configure first. No tunnel was changed.'}
$config=Read-Json $configFile
Assert-Domain $config.domain
if($config.database -ne 'HTTTBENHVIEN_SPRING_TEST' -or $config.gatewayPort -ne 18082 -or $config.backendPort -ne 18081){throw 'Wrong test configuration.'}
if(-not (Test-Path -LiteralPath $ngrok)){throw 'Install the official ngrok portable executable in .local/bin/ngrok-portable/ngrok.exe.'}
$lock=New-Object Threading.Mutex($false,'Local\VNPAY-Sandbox-Static-Tunnel-18082')
if(-not $lock.WaitOne(0)){$lock.Dispose();throw 'Another static tunnel startup is running.'}
try{
 if(Test-Path -LiteralPath $stateFile){
  $previous=Read-Json $stateFile
  $running=Get-CimInstance Win32_Process -Filter "ProcessId=$([int]$previous.ngrokPid)"
  if($running){
   if($running.ExecutablePath -ne $ngrok -or $previous.domain -ne $config.domain -or -not $running.CommandLine.Contains('--config="'+$agentConfig+'"')){throw 'Previous tunnel identity changed. Inspect before starting.'}
   Assert-Backend (Listener 18081);Check-Gateway
   Write-Output "Static tunnel already running. Website: https://$($config.domain)/ IPN: https://$($config.domain)/vnpay/ipn"
   return
  }
 }
 # Read-only SQL guard. No migration, fixture creation or payment is performed.
 $dbOutput=& sqlcmd.exe -S localhost -E -C -d HTTTBENHVIEN_SPRING_TEST -b -Q "SET NOCOUNT ON; IF DB_NAME()<>N'HTTTBENHVIEN_SPRING_TEST' THROW 50001,'Wrong test DB',1; SELECT DB_NAME();"
 if($LASTEXITCODE -ne 0 -or ($dbOutput -join '') -notlike '*HTTTBENHVIEN_SPRING_TEST*'){throw 'SQL test database preflight failed.'}
 $backend=Listener 18081
 if($backend){Assert-Backend $backend;if($WithPaymentCredentials){throw 'Backend already running. Preserve its in-memory VNPay configuration; do not restart it during pending payments.'}}
 else{
  $jar=Join-Path $project 'target/htttbenhvien-0.0.1-SNAPSHOT.jar'
  if(-not (Test-Path -LiteralPath $jar)){throw 'Existing test JAR is missing. Build separately before starting.'}
  $paymentEnv=@{VNPAY_TMN_CODE='';VNPAY_HASH_SECRET=''}
  try{
   if($WithPaymentCredentials){
    & ([scriptblock]::Create([IO.File]::ReadAllText((Join-Path $toolRoot 'merchant-dialog.ps1'))))
    if($paymentEnv.VNPAY_HASH_SECRET.Length -lt 8 -or $paymentEnv.VNPAY_HASH_SECRET -match '\s'){throw 'Invalid Sandbox Hash Secret format.'}
   }
   $properties=([Uri](Join-Path $toolRoot 'application-vnpay-sandbox.properties')).AbsoluteUri
   $jdbc='jdbc:sqlserver://localhost:1433;databaseName=HTTTBENHVIEN_SPRING_TEST;integratedSecurity=true;authenticationScheme=NativeAuthentication;encrypt=true;trustServerCertificate=true;loginTimeout=10'
   $argsText='--enable-native-access=ALL-UNNAMED "-Djava.library.path='+(Join-Path $project '.local/native')+'" -jar "'+$jar+'" --spring.config.additional-location='+$properties+' --spring.profiles.active=vnpay-sandbox --server.address=127.0.0.1 --server.port=18081 "--spring.datasource.url='+$jdbc+'" --spring.jpa.hibernate.ddl-auto=none --spring.sql.init.mode=never "--logging.file.name='+(Join-Path $runDir 'backend-static.log')+'" --VNPAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html --VNPAY_RETURN_URL=http://localhost:18081/Admin/CashierWorkspace/PaymentCallbackVnpay'
   $backend=Launch (Get-Command java.exe).Source $argsText $paymentEnv
  }finally{
   $paymentEnv.Clear()
  }
  $ready=$false
  for($i=0;$i -lt 60;$i++){try{if((Request 'http://127.0.0.1:18081/Admin/CashierWorkspace/PaymentNotificationVnpay').StatusCode -eq 200){$ready=$true;break}}catch{};Start-Sleep -Milliseconds 500}
  if(-not $ready){throw 'Test backend did not become ready. No static tunnel was started.'}
  Assert-Backend (Listener 18081)
 }
 $gateway=Listener 18082
 if(-not $gateway){$gateway=Launch (Get-Command node.exe).Source ('"'+(Join-Path $toolRoot 'gateway.cjs')+'"');Start-Sleep -Milliseconds 700}
 Check-Gateway
 # No authtoken in YAML or argv; request inspection is disabled.
 [IO.File]::WriteAllText($agentConfig,"version: 3`nagent:`n  web_addr: false`n  update_check: false`n")
 $encryptedToken=Get-Content -LiteralPath $tokenFile -Raw
 $tokenPtr=[IntPtr]::Zero
 $secureToken=$null
 $tokenBytes=$null
 try{
  if($encryptedToken.StartsWith('DPAPIv1:')){
   Add-Type -AssemblyName System.Security
   $tokenBytes=[Security.Cryptography.ProtectedData]::Unprotect([Convert]::FromBase64String($encryptedToken.Substring(8)),$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
   $tokenText=[Text.Encoding]::UTF8.GetString($tokenBytes)
  }else{
   $secureToken=ConvertTo-SecureString $encryptedToken
   $tokenPtr=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureToken)
   $tokenText=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($tokenPtr)
  }
  $ngrokArgs='http http://127.0.0.1:18082 --url=https://'+$config.domain+' --config="'+$agentConfig+'" --inspect=false --log="'+(Join-Path $runDir 'ngrok.log')+'" --log-level=warn --log-format=json'
  $agent=Launch $ngrok $ngrokArgs @{NGROK_AUTHTOKEN=$tokenText}
 }finally{$tokenText=$null;if($tokenBytes){[Array]::Clear($tokenBytes,0,$tokenBytes.Length)};if($tokenPtr -ne [IntPtr]::Zero){[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($tokenPtr)};if($secureToken){$secureToken.Dispose()}}
 Save-Json @{domain=$config.domain;website="https://$($config.domain)/";ipn="https://$($config.domain)/vnpay/ipn";ngrokPid=$agent.Id;backendPid=$(if($backend.ProcessId){$backend.ProcessId}else{$backend.Id});gatewayPid=$(if($gateway.ProcessId){$gateway.ProcessId}else{$gateway.Id});startedAt=(Get-Date).ToUniversalTime().ToString('o');verified=$false;merchantChanged=$false} $stateFile
 $verified=$false
 for($i=0;$i -lt 8;$i++){
  if($agent.HasExited){throw 'ngrok exited. Check local ngrok.log; no merchant configuration was changed.'}
  try{
   $base='https://'+$config.domain
   if((Request ($base+'/')).StatusCode -ne 200){throw 'Website not ready.'}
   $ipn=Request ($base+'/vnpay/ipn')
   if($ipn.StatusCode -ne 200 -or ($ipn.Content|ConvertFrom-Json).RspCode -ne '97'){throw 'Unexpected unsigned IPN response.'}
   try{$null=Request ($base+'/Admin/Account/Login');throw 'Admin route is exposed.'}catch{if($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404){throw}}
   $verified=$true;break
  }catch{Start-Sleep -Seconds 2}
 }
 if(-not $verified){Stop-Process -Id $agent.Id -ErrorAction SilentlyContinue;throw 'Public verification failed; the new ngrok tunnel was stopped. Existing Quick Tunnel was preserved.'}
 $state=Read-Json $stateFile;$state.verified=$true;Save-Json $state $stateFile
 [IO.File]::WriteAllText((Join-Path $runDir 'verified-urls.md'),("# VNPay Sandbox - HTTPS co dinh`n`nWebsite: https://"+$config.domain+"/`n`nIPN: https://"+$config.domain+"/vnpay/ipn`n`nDatabase: HTTTBENHVIEN_SPRING_TEST. Public verification: Website 200, unsigned IPN 200/97, Admin 404. Merchant VNPay has NOT been changed.`n"))
 Write-Output "VERIFIED Website: https://$($config.domain)/"
 Write-Output "VERIFIED IPN: https://$($config.domain)/vnpay/ipn"
 Write-Output 'Merchant VNPay unchanged. Existing Quick Tunnel preserved. No payments created or replayed.'
}finally{$lock.ReleaseMutex();$lock.Dispose()}
