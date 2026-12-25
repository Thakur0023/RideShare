$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$jar = "target/rideshare-backend-0.0.1-SNAPSHOT.jar"
if (!(Test-Path $jar)) {
    .\mvnw.cmd package
    if ($LASTEXITCODE) { exit $LASTEXITCODE }
}
java -jar $jar --spring.profiles.active=demo
