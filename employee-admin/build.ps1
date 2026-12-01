param(
    [ValidateSet('run', 'test', 'build', 'drill')]
    [string]$Task = 'run'
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Invoke-Maven {
    param([string[]]$Args)
    # Maven 把大量信息写 stderr，PowerShell 会包装成 NativeCommandError，
    # 在 $ErrorActionPreference='Stop' 下会中断脚本。这里临时放宽。
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & mvn @Args
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $prev
    }
    if ($code -ne 0) { throw "Maven 执行失败，退出码 $code" }
}

switch ($Task) {
    'test' {
        Write-Host '[test] 运行全部测试...' -ForegroundColor Cyan
        Invoke-Maven @('-q', 'test')
        Write-Host '测试通过。看报告：target\surefire-reports\' -ForegroundColor Green
    }
    'build' {
        Write-Host '[build] 打包 + 测试...' -ForegroundColor Cyan
        Invoke-Maven @('-q', 'package')
        Write-Host '产物：target\employee-admin.jar' -ForegroundColor Green
    }
    'drill' {
        Write-Host '[drill] 运行练习程序...' -ForegroundColor Cyan
        Invoke-Maven @('-q', 'compile')
        $cp = Join-Path $PSScriptRoot 'target\classes'
        foreach ($cls in @(
            'com.study.drill.BasicsDrill',
            'com.study.drill.CollectionDrill',
            'com.study.drill.DeclareTypeDrill',
            'com.study.drill.DefensiveCopyDrill',
            'com.study.drill.OopDrill',
            'com.study.pkgdemo.PkgDrill'
        )) {
            Write-Host ''
            Write-Host "===== $cls =====" -ForegroundColor Yellow
            & java '-Dstdout.encoding=UTF-8' -cp $cp $cls
        }
        Write-Host ''
        Write-Host 'ErrorDrill 会故意抛 NPE 演示堆栈，单独跑：' -ForegroundColor DarkGray
        Write-Host '  java -cp target\classes com.study.drill.ErrorDrill' -ForegroundColor DarkGray
    }
    default {
        Write-Host '[run] 编译并启动主程序...' -ForegroundColor Cyan
        Invoke-Maven @('-q', 'compile')
        $cp = Join-Path $PSScriptRoot 'target\classes'
        & java '-cp' $cp 'com.study.employee.Main'
    }
}