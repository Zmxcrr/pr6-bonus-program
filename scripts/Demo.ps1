$ErrorActionPreference = 'Stop'
$suffix = [guid]::NewGuid().ToString('N')
$userId = "demo-$suffix"
$purchase = "purchase-$suffix"
$checkout = "checkout-$suffix"
$earnBody = @{operationId="earn-$suffix";userId=$userId;orderId=$purchase} | ConvertTo-Json
$spendBody = @{operationId="spend-$suffix";userId=$userId;orderId=$checkout;points=40} | ConvertTo-Json
$refundBody = @{operationId="refund-$suffix";userId=$userId;orderId=$purchase} | ConvertTo-Json
$credit = Invoke-RestMethod 'http://localhost:8080/operations/accruals' -Method Post -ContentType 'application/json' -Body $earnBody
if ($credit.balance -ne 50) { throw 'Expected balance 50' }
$debit = Invoke-RestMethod 'http://localhost:8080/operations/spends' -Method Post -ContentType 'application/json' -Body $spendBody
if ($debit.balance -ne 10) { throw 'Expected balance 10' }
Invoke-RestMethod "http://localhost:8081/demo/refund/$purchase" -Method Post | Out-Null
$refund = Invoke-RestMethod 'http://localhost:8080/operations/refunds' -Method Post -ContentType 'application/json' -Body $refundBody
if ($refund.balance -ne -40) { throw 'Expected balance -40' }
$replay = Invoke-RestMethod 'http://localhost:8080/operations/refunds' -Method Post -ContentType 'application/json' -Body $refundBody
if ($replay.balance -ne -40) { throw 'Replay changed the balance' }
$balance = Invoke-RestMethod "http://localhost:8080/users/$userId/balance"
if ($balance.balance -ne -40) { throw 'Expected final balance -40' }
[pscustomobject]@{User=$userId;AfterAccrual=$credit.balance;AfterSpend=$debit.balance;AfterRefund=$refund.balance;Replay=$replay.balance;Final=$balance.balance}
