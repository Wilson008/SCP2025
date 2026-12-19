# Headless test of the EAtxt outline rules (arXiv:2312.10250, section 4.4 "Precise Outline").
#
#   .\run-outline-test.ps1 -Eatxt C:\path\to\unpacked\eatxt [-Out C:\path\to\output]
#
# -Eatxt is the unpacked Windows package (the folder that contains eatxt.exe). The test runs the
# outline rules (EatxtOutlineStructure) of that package on the models in ..\models.
# Needs a JDK 17+ (javac/java) on PATH or in JAVA_HOME. Exit code 0 = all checks passed.
param(
    [Parameter(Mandatory = $true)][string]$Eatxt,
    [string]$Out = (Join-Path $env:TEMP "eatxt-outline-test")
)
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$models = Join-Path $here '..\models'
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
& $javac -nowarn -encoding UTF-8 -d "$Out\classes" -cp $cp "$here\OutlineStructureTest.java"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

& $java --add-opens=java.base/java.lang=ALL-UNNAMED -cp "$cp;$Out\classes" OutlineStructureTest `
    "$here\expected-outline.txt" "$Out\actual-outline.txt" `
    "$models\wiper-functions.eatxt" "$models\wiper-hardware.eatxt" "$models\recursion.eatxt" 2>$null
exit $LASTEXITCODE
