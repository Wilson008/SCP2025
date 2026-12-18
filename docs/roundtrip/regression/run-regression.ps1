# Headless regression check for the EAXML writer (issue: optional attributes gained on export).
#
#   .\run-regression.ps1 -Eatxt C:\path\to\unpacked\eatxt [-Out C:\path\to\output]
#
# -Eatxt is the unpacked Windows package (the folder that contains eatxt.exe).
# Needs a JDK 17+ (javac/java) on PATH or in JAVA_HOME. Exit code 0 = all checks passed.
param(
    [Parameter(Mandatory = $true)][string]$Eatxt,
    [string]$Out = (Join-Path $env:TEMP "eatxt-regression")
)
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$bin = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin' } else { '' }
$javac = if ($bin) { Join-Path $bin 'javac.exe' } else { 'javac' }
$java = if ($bin) { Join-Path $bin 'java.exe' } else { 'java' }

Remove-Item -Recurse -Force $Out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$Out\classes", "$Out\lib" | Out-Null

# The EAST-ADL 2.2 metamodel is a jar inside the org.eclipse.eatop.eastadl22 bundle.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$bundle = Get-ChildItem "$Eatxt\plugins\org.eclipse.eatop.eastadl22_*.jar" | Select-Object -First 1
$zip = [System.IO.Compression.ZipFile]::OpenRead($bundle.FullName)
try {
    $entry = $zip.Entries | Where-Object { $_.FullName -eq 'lib/eastadl22.jar' }
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, "$Out\lib\eastadl22.jar", $true)
} finally { $zip.Dispose() }

$cp = "$Eatxt\plugins\*;$Out\lib\eastadl22.jar"
& $javac -nowarn -encoding UTF-8 -d "$Out\classes" -cp $cp "$here\EaxmlRegression.java"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

function Invoke-Harness([string]$outDir, [string[]]$inputs) {
    $report = & $java --add-opens=java.base/java.lang=ALL-UNNAMED -cp "$cp;$Out\classes" EaxmlRegression $outDir @inputs 2>$null
    if ($LASTEXITCODE -ne 0) { throw "EaxmlRegression failed for $inputs" }
    return $report
}

$failures = @()
function Test-That([bool]$ok, [string]$what) {
    if ($ok) { Write-Host "PASS  $what" } else { Write-Host "FAIL  $what"; $script:failures += $what }
}

# R1: export of defaults.eatxt (isElementary omitted / explicit false / explicit true)
$null = Invoke-Harness "$Out\r1" @("$here\defaults.eatxt")
$xml = Get-Content -Raw "$Out\r1\defaults.eatxt.eaxml"
$blocks = @{}
foreach ($n in 'Omitted', 'ExplicitFalse', 'ExplicitTrue') {
    $m = [regex]::Match($xml, "<SHORT-NAME>$n</SHORT-NAME>(.*?)</DESIGN-FUNCTION-TYPE>", 'Singleline')
    $blocks[$n] = $m.Groups[1].Value
}
Test-That ($blocks['Omitted'] -notmatch 'IS-ELEMENTARY') "R1 omitted isElementary is not written"
Test-That ($blocks['ExplicitFalse'] -match '<IS-ELEMENTARY>false</IS-ELEMENTARY>') "R1 explicit 'isElementary false' is written"
Test-That ($blocks['ExplicitTrue'] -match '<IS-ELEMENTARY>true</IS-ELEMENTARY>') "R1 explicit 'isElementary true' is written"
Test-That ($xml -notmatch 'xsi:nil') "R1 no xsi:nil elements for unset optional attributes"

# R2: reloading the export keeps the set/unset distinction, and saving again changes nothing
Copy-Item "$Out\r1\defaults.eatxt.eaxml" "$Out\r1\defaults_export.eaxml"
$report = Invoke-Harness "$Out\r2" @("$Out\r1\defaults_export.eaxml")
$elem = @($report | Where-Object { $_ -match 'DesignFunctionType\.isElementary' })
Test-That ($elem.Count -eq 3 -and $elem[0] -match 'false  \(unset\)' -and $elem[1] -match 'false  \(set\)' -and $elem[2] -match 'true  \(set\)') "R2 reload: omitted stays unset, explicit values stay set"
$a = (Get-Content "$Out\r1\defaults_export.eaxml" | Select-Object -Skip 1) -join "`n"
$b = (Get-Content "$Out\r2\defaults_export.eaxml.eaxml" | Select-Object -Skip 1) -join "`n"
Test-That ($a -eq $b) "R2 EAXML load/save is a fixed point"

if ($failures.Count -gt 0) { Write-Host "$($failures.Count) check(s) failed"; exit 1 }
Write-Host "All checks passed. Output: $Out"
