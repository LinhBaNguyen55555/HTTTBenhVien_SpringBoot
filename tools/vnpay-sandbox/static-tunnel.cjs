'use strict';
const path=require('node:path');
const {spawnSync}=require('node:child_process');
const modes=new Set(['Configure','Start','Stop','Check','InstallStartup','RemoveStartup']);
const mode=process.argv[2]||'Start';
if(!modes.has(mode)||process.argv.slice(3).some(x=>x!=='--payment-credentials')){
 console.error('Usage: node tools/vnpay-sandbox/static-tunnel.cjs Configure|Start|Stop|Check|InstallStartup|RemoveStartup [--payment-credentials]');
 process.exit(1);
}
// Load only the bundled local script in memory, as the existing Sandbox dialog does.
// No system execution policy changes, no token in argv, no downloaded scripts.
const code="$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; try { & ([scriptblock]::Create([IO.File]::ReadAllText((Join-Path $env:VNPAY_STATIC_SCRIPT_ROOT 'static-tunnel.ps1')))) -Mode '"+mode+"'"+(process.argv.includes('--payment-credentials')?' -WithPaymentCredentials':'')+" } catch { [Console]::Error.WriteLine($_.Exception.Message); exit 1 }";
const result=spawnSync('powershell.exe',['-NoProfile','-EncodedCommand',Buffer.from(code,'utf16le').toString('base64')],{
 cwd:path.resolve(__dirname,'../..'),stdio:'inherit',windowsHide:true,
 env:{...process.env,VNPAY_STATIC_SCRIPT_ROOT:__dirname,VNPAY_STATIC_NODE:process.execPath}
});
process.exitCode=result.status??1;
