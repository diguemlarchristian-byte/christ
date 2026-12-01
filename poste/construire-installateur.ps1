# Fabrique l'installateur du logiciel pour un poste de travail.
#
# Le resultat est un fichier unique a double-cliquer, qui n'exige rien sur l'ordinateur de
# destination : ni Java, ni MySQL, ni droits administrateur. Le moteur Java voyage dans le
# paquet, et la base de donnees devient un fichier.
#
# La chaine n'utilise que des outils deja presents :
#   jpackage  fourni avec le JDK, assemble le logiciel et un moteur Java reduit
#   csc.exe   le compilateur C# livre avec Windows, pour le programme d'installation
#
# WiX n'est pas installe sur le poste de fabrication, donc « jpackage --type exe » est hors
# de portee. IExpress, l'outil Windows equivalent, a ete essaye et ecarte : il n'attend pas
# la fin du script qu'il lance et efface ses fichiers temporaires sous ses pieds.
#
#   .\poste\construire-installateur.ps1
#   .\poste\construire-installateur.ps1 -SansReconstruire   (reutilise target\administration.jar)

param(
    [switch] $SansReconstruire,
    [string] $Destination = (Join-Path $env:USERPROFILE "Downloads")
)

$ErrorActionPreference = "Stop"
$racine = Split-Path -Parent $PSScriptRoot
$travail = Join-Path $env:TEMP "edusystem-paquet"
$nom = "EduSystem Pro"

function Etape($n, $texte) { Write-Host "`n[$n] $texte" -ForegroundColor Cyan }

# --- Outils ------------------------------------------------------------------------------
$jdk = Split-Path -Parent (Split-Path -Parent (Get-Command java).Source)
if (-not (Test-Path (Join-Path $jdk "bin\jpackage.exe"))) {
    $jdk = (Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\jpackage.exe") } |
            Sort-Object Name -Descending | Select-Object -First 1).FullName
}
if (-not $jdk) { throw "Aucun JDK avec jpackage. Il faut un JDK, pas seulement un JRE." }
$jpackage = Join-Path $jdk "bin\jpackage.exe"
$csc = Get-ChildItem "C:\Windows\Microsoft.NET\Framework64" -Filter csc.exe -Recurse |
       Sort-Object FullName -Descending | Select-Object -First 1
if (-not $csc) { throw "Le compilateur C# de Windows est introuvable." }

Remove-Item $travail -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $travail, (Join-Path $travail "entree") | Out-Null

# --- 1. L'archive du logiciel -------------------------------------------------------------
if (-not $SansReconstruire) {
    Etape 1 "Construction du logiciel et execution des tests"
    Push-Location $racine
    try { & ".\mvnw.cmd" -o package; if ($LASTEXITCODE -ne 0) { throw "La construction a echoue." } }
    finally { Pop-Location }
} else {
    Etape 1 "Archive existante reutilisee"
}
Copy-Item (Join-Path $racine "target\administration.jar") (Join-Path $travail "entree") -Force

# --- 2. L'icone ---------------------------------------------------------------------------
Etape 2 "Dessin de l'icone"
Copy-Item (Join-Path $PSScriptRoot "Icone.java") $travail -Force
Push-Location $travail
try { & java Icone.java edusystem.ico } finally { Pop-Location }

# --- 3. Le logiciel et son moteur Java ----------------------------------------------------
# Le drapeau edusystem.poste est ce qui distingue cette copie de celle du serveur : il fait
# basculer le logiciel sur une base en fichier, un port libre et l'ouverture du navigateur.
Etape 3 "Assemblage avec un moteur Java reduit"
& $jpackage --type app-image --name $nom --app-version 0.2 `
    --vendor "EduSystem" --description "Administration scolaire hors connexion" `
    --icon (Join-Path $travail "edusystem.ico") `
    --input (Join-Path $travail "entree") --main-jar administration.jar `
    --main-class org.springframework.boot.loader.launch.JarLauncher `
    --java-options "-Dedusystem.poste=true" --java-options "-Xmx512m" `
    --java-options "-Dfile.encoding=UTF-8" --java-options "-Djava.awt.headless=false" `
    --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=zip-6" `
    --win-console --dest (Join-Path $travail "sortie")
if ($LASTEXITCODE -ne 0) { throw "jpackage a echoue." }

Etape 4 "Compression"
$zip = Join-Path $travail "EduSystemPro.zip"
Compress-Archive -Path (Join-Path $travail "sortie\$nom\*") -DestinationPath $zip -CompressionLevel Optimal

# --- 5. Le programme d'installation -------------------------------------------------------
# csc lit la source dans la page de codes du systeme s'il n'y trouve pas de marque UTF-8 :
# sans elle, les accents des messages affiches a l'ecole deviennent du charabia.
Etape 5 "Compilation du programme d'installation"
$source = Join-Path $travail "Installateur.cs"
Copy-Item (Join-Path $PSScriptRoot "Installateur.cs") $source -Force
$texte = [System.IO.File]::ReadAllText($source, [System.Text.Encoding]::UTF8)
[System.IO.File]::WriteAllText($source, $texte, (New-Object System.Text.UTF8Encoding $true))

$nu = Join-Path $travail "installateur-nu.exe"
& $csc.FullName /nologo /target:winexe /optimize+ /platform:anycpu "/out:$nu" `
    "/win32icon:$(Join-Path $travail 'edusystem.ico')" `
    /reference:System.dll /reference:System.Drawing.dll /reference:System.Windows.Forms.dll `
    /reference:System.IO.Compression.dll /reference:System.IO.Compression.FileSystem.dll $source
if (-not (Test-Path $nu)) { throw "La compilation du programme d'installation a echoue." }

# --- 6. Collage ---------------------------------------------------------------------------
# L'archive se colle derriere le programme. Windows ignore ce qui suit un executable : le
# fichier reste valide. Les seize derniers octets portent la longueur puis la signature, que
# le programme relit pour retrouver l'archive.
Etape 6 "Assemblage du fichier final"
$final = Join-Path $Destination "Installer-EduSystem-Pro.exe"
Remove-Item $final -Force -ErrorAction SilentlyContinue
$flux = [System.IO.File]::Create($final)
try {
    foreach ($f in @($nu, $zip)) {
        $e = [System.IO.File]::OpenRead($f)
        try { $e.CopyTo($flux, 1MB) } finally { $e.Close() }
    }
    $flux.Write([BitConverter]::GetBytes([int64](Get-Item $zip).Length), 0, 8)
    $flux.Write([byte[]](0x45,0x44,0x55,0x53,0x59,0x53,0x30,0x31), 0, 8)  # EDUSYS01
} finally { $flux.Close() }

Write-Host ""
Write-Host ("  $final  —  {0:N0} Mo" -f ((Get-Item $final).Length/1MB)) -ForegroundColor Green
Write-Host ""
