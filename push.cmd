@echo off
rem 智能 push: 全局配置 -> 127.0.0.1:7897(Clash) -> 127.0.0.1:57890(WorkBuddy)
rem 每条路重试 3 次（57890 偶发 502，重试就好）。代理开关随意，双击或命令行执行。
cd /d %~dp0

call :try "" || call :try "http://127.0.0.1:7897" || call :try "http://127.0.0.1:57890"
if errorlevel 1 (
  echo [push] three routes all failed, check network.
  exit /b 1
)
echo [push] done.
goto :eof

:try
set P=%~1
set N=0
:retry
if "%P%"=="" (
  git push origin main %*
) else (
  git -c http.proxy=%P% -c https.proxy=%P% push origin main %*
)
if not errorlevel 1 goto :eof
set /a N+=1
echo [push] route "%P%" failed, try %N%/3 ...
if %N% lss 3 goto :retry
exit /b 1
