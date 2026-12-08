@echo off
setlocal
set "DL2_INSTALL_ROOT=%~dp0.."
set "DL2_LAUNCHER=%DL2_INSTALL_ROOT%\app\dl2-launcher-0.1.0-SNAPSHOT.jar"
set "DL2_CLASSPATH=%DL2_INSTALL_ROOT%\app\*"
if exist "%DL2_INSTALL_ROOT%\runtime\jre-17\bin\java.exe" (
  set "DL2_JAVA=%DL2_INSTALL_ROOT%\runtime\jre-17\bin\java.exe"
) else (
  set "DL2_JAVA=java"
)
"%DL2_JAVA%" -cp "%DL2_CLASSPATH%" com.dl2.launcher.LauncherMain --mode classic --install-root "%DL2_INSTALL_ROOT%" --classpath "%DL2_CLASSPATH%" -- %*
exit /b %ERRORLEVEL%
