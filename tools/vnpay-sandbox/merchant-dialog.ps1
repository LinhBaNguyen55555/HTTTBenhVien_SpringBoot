Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
$form=New-Object Windows.Forms.Form
$form.Text='VNPay Sandbox | Merchant - HTTTBENHVIEN_SPRING_TEST'
$form.ClientSize=New-Object Drawing.Size(540,220)
$form.StartPosition='CenterScreen'
$form.TopMost=$true
$form.Font=New-Object Drawing.Font('Segoe UI',10)
function Field($name,$y){
 $l=New-Object Windows.Forms.Label
 $l.Text=$name
 $l.SetBounds(16,$y,140,30)
 $form.Controls.Add($l)
 $t=New-Object Windows.Forms.TextBox
 $t.SetBounds(165,$y,350,30)
 $t.UseSystemPasswordChar=$true
 $form.Controls.Add($t)
 return $t
}
$tm=Field 'TMN_CODE' 20
$hs=Field 'HASH_SECRET' 65
$note=New-Object Windows.Forms.Label
$note.SetBounds(16,108,500,55)
$note.Text='Chi nhap Merchant Sandbox. Kiem tra chu ky cu, khong tu thanh toan. Khong luu khoa moi vao dia.'
$form.Controls.Add($note)
$b=New-Object Windows.Forms.Button
$b.SetBounds(270,170,245,36)
$b.Text='Kiem tra va khoi dong'
$b.DialogResult='OK'
$form.AcceptButton=$b
$form.Controls.Add($b)
$history=@()
$runFile=Join-Path $runDir 'current-merchant-run.txt'
if(Test-Path -LiteralPath $runFile){
 $runId=[guid]::Parse((Get-Content -Raw -LiteralPath $runFile).Trim()).ToString()
 $planPath=Join-Path $runDir ("acceptance-"+$runId+"-checkouts.json")
 if(Test-Path -LiteralPath $planPath){
  $plan=Get-Content -Raw -LiteralPath $planPath | ConvertFrom-Json
  if($plan.invoiceUrl -and $plan.prescriptionUrl){$history=@($plan.invoiceUrl,$plan.prescriptionUrl)}
 }
}
if(!$history.Count){$note.Text='May nay chua co lich su. Chi kiem tra dinh dang, khong xac minh Merchant voi VNPay.'}
$status=Join-Path $runDir 'merchant-validation.status'
[IO.File]::WriteAllText($status,'Waiting')
try{
 while($form.ShowDialog() -eq 'OK'){
  $id=$tm.Text.Trim()
  $key=$hs.Text.Trim()
  $hs.Clear()
  if($id -notmatch '^[a-zA-Z0-9_-]{4,64}$' -or $key -notmatch '^\S{8,128}$'){$note.Text='Sai dinh dang. Vui long nhap lai.';continue}
  $matchCount=0
  $same=$false
  foreach($url in $history){
   $parts=([uri]$url).Query.Substring(1) -split '&vnp_SecureHash='
   if(($parts[0] -split '&') -ccontains ('vnp_TmnCode='+$id)){
    $same=$true
    $mac=New-Object Security.Cryptography.HMACSHA512
    try{
     $mac.Key=[Text.Encoding]::UTF8.GetBytes($key)
     $hash=[BitConverter]::ToString($mac.ComputeHash([Text.Encoding]::UTF8.GetBytes($parts[0]))).Replace('-','')
     if($hash -eq $parts[1]){$matchCount++}
    }finally{$mac.Dispose()}
   }
  }
  if($same -and $matchCount -ne 2){$note.Text='Chu ky khong khop hai giao dich cu. Kiem tra lai HASH_SECRET.';continue}
  $paymentEnv.VNPAY_TMN_CODE=$id
  $paymentEnv.VNPAY_HASH_SECRET=$key
  [IO.File]::WriteAllText($status,$(if($same){'MatchedBoth'}elseif(!$history.Count){'FormatOnly'}else{'DifferentMerchant'}))
  return
 }
 [IO.File]::WriteAllText($status,'Cancelled')
 throw 'Cancelled'
}finally{$form.Dispose();$key=$null}
