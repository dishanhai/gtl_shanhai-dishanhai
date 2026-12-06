const fs = require('node:fs');

if (process.platform !== 'win32') {
    process.exit(0);
}

const gitBash = 'C:/Program Files/Git/bin/bash.exe';
const windowsPowerShell = 'C:/Windows/System32/WindowsPowerShell/v1.0/powershell.exe';

const launcher = /^\s*&[ \t]+'C:[\\/]Program Files[\\/]Git[\\/]bin[\\/]bash\.exe'[ \t]+--noprofile[ \t]+--norc[ \t]+-c[ \t]+'(?:[^'\u2018\u2019\u201A\u201B]|'')*'\s*$/i;
let command;
try {
    command = JSON.parse(fs.readFileSync(0, 'utf8')).tool_input?.command;
} catch {
    process.stderr.write('读取 Codex 终端命令失败。\n');
    process.exit(2);
}

if (!fs.existsSync(gitBash)) {
    process.stderr.write(`找不到 Git Bash：${gitBash}。\n`);
    process.exit(2);
}

if (typeof command !== 'string' || !launcher.test(command)) {
    process.stderr.write([
        '本项目的 Windows 终端命令必须由 Git for Windows 的 Bash 执行。',
        "请使用 & 'C:/Program Files/Git/bin/bash.exe' --noprofile --norc -c '您的 Bash 命令'。",
        `如 exec_command 报 WindowsApps/pwsh.exe（1920），请将工具的 shell 显式设为 ${windowsPowerShell}，并传 login=false；不要用商店别名重试，也不必另跑 Test-Path。`,
        '将所有操作放进 -c 参数，参数中的 ASCII 单引号写两次。',
        '',
    ].join('\n'));
    process.exit(2);
}
