@echo off
rem Run the grader (33 JUnit tests) once and print the score. Same as: mvnw test
setlocal
cd /d "%~dp0"
call "%~dp0mvnw.cmd" -q test
pause
