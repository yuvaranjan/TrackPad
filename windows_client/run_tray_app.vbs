Set WshShell = CreateObject("WScript.Shell")
Set FSO = CreateObject("Scripting.FileSystemObject")
scriptDir = FSO.GetParentFolderName(WScript.ScriptFullName)
WshShell.CurrentDirectory = scriptDir

If FSO.FileExists(scriptDir & "\.venv\Scripts\pythonw.exe") Then
    WshShell.Run """" & scriptDir & "\.venv\Scripts\pythonw.exe"" trackpad_server.py", 0, False
Else
    WshShell.Run "pythonw trackpad_server.py", 0, False
End If
