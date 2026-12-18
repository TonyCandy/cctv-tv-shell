@echo off
rem 智能 push: 直连 -> 7897(Clash) -> 57890(WorkBuddy)
cd /d %~dp0

git push origin main %* && goto :ok

echo [push] 默认失败, 尝试代理 127.0.0.1:7897 ...
git -c http.proxy=http://127.0.0.1:7897 -c https.proxy=http://127.0.0.1:7897 push origin main %* && goto :ok

echo [push] 7897 不通, 尝试代理 127.0.0.1:57890 ...
git -c http.proxy=http://127.0.0.1:57890 -c https.proxy=http://127.0.0.1:57890 push origin main %* && goto :ok

echo [push] 三条路都失败: 检查网络后重试。
exit /b 1

:ok
echo [push] 完成。
