param([switch]$Configure, [string]$NativeDirectory = $env:VNPAY_JDBC_NATIVE_DIR)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$credentialDirectory = Join-Path $env:LOCALAPPDATA 'HTTTBenhVien'
$credentialPath = Join-Path $credentialDirectory 'sandbox-8081.credential.xml'
if ($Configure -or !(Test-Path -LiteralPath $credentialPath)) {
    $merchant = (Read-Host 'VNPay Sandbox TMN_CODE').Trim()
    if ($merchant -notmatch '^[a-zA-Z0-9_-]{4,64}$') { throw 'TMN_CODE khong hop le.' }
    $secret = Read-Host 'VNPay Sandbox HASH_SECRET' -AsSecureString
    if ($secret.Length -lt 8) { throw 'HASH_SECRET qua ngan.' }
    New-Item -ItemType Directory -Path $credentialDirectory -Force | Out-Null
    [pscredential]::new($merchant, $secret) | Export-Clixml -LiteralPath $credentialPath
}
$credential = Import-Clixml -LiteralPath $credentialPath
$jar = (Resolve-Path 'target/htttbenhvien-0.0.1-SNAPSHOT.jar').Path
$listener = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($listener) {
    throw 'Cong 8081 dang duoc dung. Hay dung web truoc khi khoi dong lai.'
}
if (!$NativeDirectory) {
    $NativeDirectory = Join-Path $PSScriptRoot '.local/native'
    if (!(Test-Path -LiteralPath $NativeDirectory)) {
        $previousDirectory = Join-Path $PSScriptRoot '..\..\HTTTBenhVien_SpringBoot-main\.local\native'
        if (Test-Path -LiteralPath $previousDirectory) { $NativeDirectory = $previousDirectory }
    }
}
if (!(Test-Path -LiteralPath $NativeDirectory -PathType Container)) {
    throw 'Dat DLL JDBC vao .local/native hoac chi dinh -NativeDirectory.'
}
$NativeDirectory = (Resolve-Path -LiteralPath $NativeDirectory).Path
$env:VNPAY_TMN_CODE = $credential.UserName
$env:VNPAY_HASH_SECRET = $credential.GetNetworkCredential().Password
try {
    & java --enable-native-access=ALL-UNNAMED "-Djava.library.path=$NativeDirectory" -jar $jar '--server.address=127.0.0.1' '--server.port=8081' '--spring.datasource.url=jdbc:sqlserver://localhost:1433;databaseName=HTTTBENHVIEN;integratedSecurity=true;authenticationScheme=NativeAuthentication;encrypt=true;trustServerCertificate=true;loginTimeout=10' '--hospital.payment-ledger-enabled=true' '--VNPAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html' '--VNPAY_RETURN_URL=http://127.0.0.1:8081/Admin/CashierWorkspace/PaymentCallbackVnpay'
} finally {
    Remove-Item Env:VNPAY_TMN_CODE, Env:VNPAY_HASH_SECRET -ErrorAction SilentlyContinue
}
