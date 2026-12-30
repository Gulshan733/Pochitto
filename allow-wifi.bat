@echo off
title Pochitto Wi-Fi access
rem Lets phones on your PRIVATE network reach Pochitto. Run once; it asks for administrator rights.
net session >nul 2>nul
if errorlevel 1 (
  powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
  exit /b
)
netsh advfirewall firewall delete rule name="Pochitto" >nul 2>nul
netsh advfirewall firewall add rule name="Pochitto" dir=in action=allow protocol=TCP localport=8765 profile=private
netsh advfirewall firewall add rule name="Pochitto" dir=in action=allow protocol=UDP localport=8766 profile=private
rem A "Cancel" on the first firewall popup leaves a block rule for Java that wins over the rules above.
powershell -NoProfile -Command "$m=(cmd /c 'java -XshowSettings:properties -version 2>&1' | Select-String 'java.home = (.+)').Matches[0].Groups[1].Value.Trim(); $p=\"$m\bin\java.exe\",\"$m\bin\javaw.exe\"; Get-NetFirewallApplicationFilter | Where-Object { $p -contains $_.Program } | Get-NetFirewallRule | Where-Object { $_.Action -eq 'Block' -and $_.Direction -eq 'Inbound' } | Remove-NetFirewallRule"
echo.
echo Done. Make sure this Wi-Fi network is set to Private in Windows settings.
pause
