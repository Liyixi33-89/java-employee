# 端到端场景验证（带断言、失败即退出非零）
#
# 用法：powershell -File run-samples.ps1
#
# 设计要点（沿用 V0.1 的教训）：
#   1. 每个场景声明期望输出片段，缺任何一条即判定失败
#   2. 用独立的临时数据文件，不碰项目里的 data/employees.txt
#   3. 任一场景失败，脚本以退出码 1 结束
#
# 注意：不要用 PowerShell 管道喂输入给 java，PS 5.1 会按控制台代码页转码，
# 中文姓名会变成 ??。这里统一落到 UTF-8 文件，再用 cmd 重定向输入。
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# ---------- 编译（必须是最新产物）----------
Write-Host '[1/2] 编译...' -ForegroundColor Cyan
$prev = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
& mvn -q compile 2>&1 | Out-Null
$compileCode = $LASTEXITCODE
$ErrorActionPreference = $prev
if ($compileCode -ne 0) { throw "编译失败，退出码 $compileCode" }

$classes = (Resolve-Path 'target\classes').Path
$MAIN = 'com.study.employee.Main'

# ---------- 每次运行用全新的临时目录 ----------
$root = Join-Path $env:TEMP ("v02_" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $root -Force | Out-Null
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

$script:Failures = @()
$script:Passed = 0

function Invoke-App {
    param(
        [string[]]$Lines,
        [string]$DataFile,
        [string[]]$ExtraArgs = @()
    )
    $id = [guid]::NewGuid().ToString('N')
    $inFile = Join-Path $root "in_$id.txt"
    $outFile = Join-Path $root "out_$id.txt"
    [IO.File]::WriteAllText($inFile, ($Lines -join "`r`n") + "`r`n", $Utf8NoBom)

    $argStr = "--file `"$DataFile`""
    if ($ExtraArgs.Count -gt 0) { $argStr = ($ExtraArgs -join ' ') }

    cmd /c "java -cp `"$classes`" $MAIN $argStr < `"$inFile`" > `"$outFile`" 2>&1"
    $code = $LASTEXITCODE
    $output = if (Test-Path $outFile) { [IO.File]::ReadAllText($outFile, [Text.Encoding]::UTF8) } else { '' }
    return @{ ExitCode = $code; Output = $output }
}

function Assert-Scenario {
    param(
        [string]$Name,
        [hashtable]$Result,
        [string[]]$Expect,
        [string[]]$Reject = @(),
        [int]$ExpectExit = 0
    )
    $problems = @()
    if ($Result.ExitCode -ne $ExpectExit) {
        $problems += "退出码 $($Result.ExitCode)（期望 $ExpectExit）"
    }
    foreach ($p in $Expect) {
        if ($Result.Output -notlike "*$p*") { $problems += "缺少期望输出：$p" }
    }
    foreach ($p in $Reject) {
        if ($Result.Output -like "*$p*") { $problems += "出现了不该有的输出：$p" }
    }

    if ($problems.Count -eq 0) {
        Write-Host "[PASS] $Name" -ForegroundColor Green
        $script:Passed++
    } else {
        Write-Host "[FAIL] $Name" -ForegroundColor Red
        $problems | ForEach-Object { Write-Host "       - $_" -ForegroundColor Red }
        Write-Host '       ---- 实际输出 ----' -ForegroundColor DarkGray
        $Result.Output -split "`n" | Where-Object { $_.Trim() } | Select-Object -First 25 |
            ForEach-Object { Write-Host "       $_" -ForegroundColor DarkGray }
        $script:Failures += $Name
    }
}

Write-Host '[2/2] 场景验证...' -ForegroundColor Cyan

# ============================================================
# 场景 1：新增并落盘，重启后数据一致（验收 ①）
# ============================================================
$f1 = Join-Path $root 'data1\emp.txt'
$x1 = Invoke-App -DataFile $f1 -Lines @('1','E001','张三','2024-03-01','1','E002','李四','2023-07-15','0')
Assert-Scenario -Name '新增两条并写入文件' -Result $x1 -Expect @(
    '新增成功：E001  张三  入职:2024-03-01'
    '新增成功：E002  李四  入职:2023-07-15'
)

$x1b = Invoke-App -DataFile $f1 -Lines @('2','0')
Assert-Scenario -Name '重启后数据仍在且中文正确（验收①）' -Result $x1b -Expect @(
    '共 2 条'
    '1. E001  张三  入职:2024-03-01'
    '2. E002  李四  入职:2023-07-15'
)

# ============================================================
# 场景 2：文件缺失自动创建
# ============================================================
$f2 = Join-Path $root 'data2\not-exists.txt'
$x2 = Invoke-App -DataFile $f2 -Lines @('2','0')
Assert-Scenario -Name '文件缺失时自动创建空数据' -Result $x2 -Expect @('当前没有员工记录。')

# ============================================================
# 场景 3：日期校验（含严格模式）
# ============================================================
$f3 = Join-Path $root 'data3\emp.txt'
$x3 = Invoke-App -DataFile $f3 -Lines @(
    '1','E001','张三','2024-02-30',
    '1','E001','张三','2999-01-01',
    '1','E001','张三','2024/01/01',
    '1','E001','张三','2024-02-29',
    '0'
)
Assert-Scenario -Name '日期校验：2月30日/未来/格式错被拒，闰日通过' -Result $x3 -Expect @(
    '新增失败：日期格式错误'
    '新增失败：入职日期不能是未来日期'
    '新增成功：E001  张三  入职:2024-02-29'
)

# ============================================================
# 场景 4：工号与姓名规则
# ============================================================
$f4 = Join-Path $root 'data4\emp.txt'
$x4 = Invoke-App -DataFile $f4 -Lines @(
    '1','E001','张三','',
    '1','E001','王五','',
    '1','','张三','',
    '1','A','张三','',
    '1','E002','  ','',
    '2','0'
)
Assert-Scenario -Name '工号重复/空/格式非法/姓名空 全部被拒' -Result $x4 -Expect @(
    '新增成功：E001  张三'
    '新增失败：工号已存在'
    '新增失败：工号不能为空'
    '新增失败：工号格式错误'
    '新增失败：姓名不能为空'
    '共 1 条'
)

# ============================================================
# 场景 5：姓名含分隔符被拒绝（文件格式安全）
# ============================================================
$f5 = Join-Path $root 'data5\emp.txt'
$x5 = Invoke-App -DataFile $f5 -Lines @('1','E001','张|三','2024-01-01','1','E001','张,三','2024-01-01','2','0')
Assert-Scenario -Name '姓名含 | 被拒，含逗号允许（分隔符选择正确）' -Result $x5 -Expect @(
    '保存失败'
    '分隔符'
    '新增成功：E001  张,三'
)

# ============================================================
# 场景 6：修改/删除 + 重启保持（验收 ③④）
# ============================================================
$f6 = Join-Path $root 'data6\emp.txt'
$x6 = Invoke-App -DataFile $f6 -Lines @(
    '1','E001','张三','2024-01-01',
    '1','E002','李四','2024-02-01',
    '4','E001','张三丰',
    '5','E002','DELETE',
    '0'
)
Assert-Scenario -Name '修改姓名 + 删除记录' -Result $x6 -Expect @(
    '修改成功：E001  张三丰'
    '删除成功：E002  李四'
)
$x6b = Invoke-App -DataFile $f6 -Lines @('2','0')
Assert-Scenario -Name '重启后修改与删除均保留（验收③④）' -Result $x6b -Expect @(
    '共 1 条'
    'E001  张三丰'
) -Reject @('李四')

# ============================================================
# 场景 7：排序（独立扩展）
# ============================================================
$f7 = Join-Path $root 'data7\emp.txt'
$x7 = Invoke-App -DataFile $f7 -Lines @(
    '1','E003','王五','2024-01-01',
    '1','E001','张三','2024-03-01',
    '1','E002','李四','2024-02-01',
    '7','9','0'
)
Assert-Scenario -Name '按工号排序：首条应为 E001' -Result $x7 -Expect @(
    '1. E001  张三  入职:2024-03-01'
    '2. E002  李四  入职:2024-02-01'
    '3. E003  王五  入职:2024-01-01'
)

# 按姓名排序：张三(5F20) < 李四(674E) < 王五(738B)
$x7b = Invoke-App -DataFile $f7 -Lines @('9','0')
Assert-Scenario -Name '按姓名排序：张三 < 李四 < 王五' -Result $x7b -Expect @(
    '1. E001  张三  入职:2024-03-01'
    '2. E002  李四  入职:2024-02-01'
    '3. E003  王五  入职:2024-01-01'
)

# 排序不能改动文件行序（插入顺序 E003,E001,E002）
$x7c = Invoke-App -DataFile $f7 -Lines @('2','0')
Assert-Scenario -Name '排序后默认列表仍是插入顺序（不改动存储）' -Result $x7c -Expect @(
    '1. E003  王五'
    '2. E001  张三'
    '3. E002  李四'
)

# ============================================================
# 场景 8：损坏文件 → 启动失败，原文件不被清空（验收 ⑤）
# ============================================================
$f8 = Join-Path $root 'data8\emp.txt'
New-Item -ItemType Directory -Path (Split-Path $f8) -Force | Out-Null
$corrupted = "# h`r`nE001|张三|2024-01-01`r`nE002|李四`r`n"
[IO.File]::WriteAllText($f8, $corrupted, $Utf8NoBom)
$hashBefore = (Get-FileHash $f8 -Algorithm MD5).Hash

$x8 = Invoke-App -DataFile $f8 -Lines @('2','0')
Assert-Scenario -Name '损坏文件导致启动失败且提示行号（验收⑤）' -Result $x8 -Expect @(
    '启动失败'
    '第 3 行'
    '不会自动清空'
) -ExpectExit 1

$hashAfter = (Get-FileHash $f8 -Algorithm MD5).Hash
if ($hashBefore -eq $hashAfter) {
    Write-Host '[PASS] 损坏文件内容未被修改（MD5 一致）' -ForegroundColor Green
    $script:Passed++
} else {
    Write-Host '[FAIL] 损坏文件被改动了！' -ForegroundColor Red
    $script:Failures += '损坏文件未被修改'
}

# ============================================================
# 场景 9：重复工号文件 → 拒绝加载
# ============================================================
$f9 = Join-Path $root 'data9\emp.txt'
New-Item -ItemType Directory -Path (Split-Path $f9) -Force | Out-Null
[IO.File]::WriteAllText($f9, "E001|张三|2024-01-01`r`nE001|李四|2024-02-01`r`n", $Utf8NoBom)
$x9 = Invoke-App -DataFile $f9 -Lines @('2','0')
Assert-Scenario -Name '重复工号文件被拒绝加载' -Result $x9 -Expect @(
    '启动失败'
    '工号重复'
) -ExpectExit 1

# ============================================================
# 场景 10：内存模式不落盘（存储可切换）
# ============================================================
$x10 = Invoke-App -DataFile '' -ExtraArgs @('--memory') -Lines @('1','E001','张三','2024-01-01','2','0')
Assert-Scenario -Name '--memory 模式可正常增查（不写文件）' -Result $x10 -Expect @(
    '内存模式'
    '新增成功：E001  张三'
    '共 1 条'
)

# ============================================================
# 场景 11：非法菜单输入与 EOF
# ============================================================
$f11 = Join-Path $root 'data11\emp.txt'
$x11 = Invoke-App -DataFile $f11 -Lines @('abc','','9','-1','2')
Assert-Scenario -Name '非法输入不中断 / EOF 干净退出' -Result $x11 -Expect @(
    '无效选项："abc"'
    '输入为空，请输入 0-9 之间的数字。'
    '输入流已结束，程序退出。'
)

# ============================================================
# 汇总
# ============================================================
Remove-Item $root -Recurse -Force -ErrorAction SilentlyContinue
Write-Host ''
if ($script:Failures.Count -eq 0) {
    Write-Host "全部 $($script:Passed) 个场景通过。" -ForegroundColor Green
    exit 0
} else {
    Write-Host "通过 $($script:Passed) 个，失败 $($script:Failures.Count) 个：" -ForegroundColor Red
    $script:Failures | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
    exit 1
}