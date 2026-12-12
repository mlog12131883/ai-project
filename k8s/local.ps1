param([ValidateSet('up','start','stop','status')][string]$Action = 'up')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$state = Join-Path $root '.k3d'
$k3d = Join-Path $state 'k3d.exe'
$config = Join-Path $state 'config.yaml'
$name = 'commerce-desk'
function Invoke-Checked($program, [string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE) { throw "$program $($arguments[0]) failed ($LASTEXITCODE)" }
}
New-Item -ItemType Directory -Force $state | Out-Null
$hash = '49d0b9c796f5b8ba6f58a1dd5469e8b7b34bf9b6ce9078633eedb2789680a034'
if (!(Test-Path $k3d)) {
    Invoke-WebRequest -UseBasicParsing 'https://github.com/k3d-io/k3d/releases/download/v5.9.0/k3d-windows-amd64.exe' -OutFile "$k3d.tmp"
    if ((Get-FileHash "$k3d.tmp").Hash -ne $hash) { throw 'Invalid k3d download' }
    Move-Item "$k3d.tmp" $k3d
}
if ((Get-FileHash $k3d).Hash -ne $hash) { throw 'Invalid k3d checksum' }
if ($Action -eq 'stop') {
    Invoke-Checked $k3d @('cluster','stop',$name)
    return
}
if ($Action -eq 'start') {
    Invoke-Checked $k3d @('cluster','start',$name)
}
if ($Action -eq 'up') {
    $clusters = Invoke-Checked $k3d @('cluster','list','-o','json') | ConvertFrom-Json
    if ($clusters.name -notcontains $name) {
        Invoke-Checked $k3d @('cluster','create',$name,'--api-port','127.0.0.1:16443',
            '-p','127.0.0.1:18080:30080@server:0','--kubeconfig-update-default=false',
            '--kubeconfig-switch-context=false','--k3s-arg','--disable=traefik,servicelb,metrics-server@server:0')
    } elseif ((Invoke-Checked docker @('inspect','-f','{{.State.Running}}',"k3d-$name-server-0")) -ne 'true') {
        Invoke-Checked $k3d @('cluster','start',$name)
    }
}
$credentials = Invoke-Checked $k3d @('kubeconfig','get',$name)
$credentials | Set-Content -Encoding ascii $config
$target = @('--kubeconfig',$config,'--context',"k3d-$name",'-n','desk')
if ($Action -eq 'up') {
    $manifest = Get-Content -Raw (Join-Path $PSScriptRoot 'desk.yaml')
    $images = @()
    foreach ($component in 'backend','frontend') {
        $image = "desk-${component}:local"
        $digest = Invoke-Checked docker @('build','-q','-t',$image,(Join-Path $root $component))
        $tag = "desk-${component}:" + $digest.Split(':')[-1].Substring(0,16)
        Invoke-Checked docker @('tag',$image,$tag)
        $images += $tag
        $manifest = $manifest.Replace($image,$tag)
    }
    Invoke-Checked $k3d (@('image','import','-c',$name) + $images)
    Invoke-Checked kubectl ($target + @('wait','--for=condition=Ready','node','--all','--timeout=120s'))
    if (!(Invoke-Checked kubectl ($target + @('get','namespace','desk','--ignore-not-found','-o','name')))) {
        Invoke-Checked kubectl ($target + @('create','namespace','desk'))
    }
    if (!(Invoke-Checked kubectl ($target + @('get','secret','database','--ignore-not-found','-o','name')))) {
        $password = [guid]::NewGuid().ToString('N')
        @{apiVersion='v1'; kind='Secret'; metadata=@{name='database'}; stringData=@{password=$password}} |
            ConvertTo-Json | kubectl @target create -f -
        if ($LASTEXITCODE) { throw 'Database secret creation failed' }
    }
    $manifest | kubectl @target apply -f -
    if ($LASTEXITCODE) { throw 'Deployment failed' }
}
if ($Action -ne 'status') {
    foreach ($component in 'db','backend','frontend') {
        Invoke-Checked kubectl ($target + @('rollout','status',"deployment/$component",'--timeout=180s'))
    }
}
Invoke-Checked kubectl ($target + @('get','pods,svc,pvc'))
$url = 'http://127.0.0.1:18080'
for ($attempt = 0; ; $attempt++) {
    try {
        $orders = Invoke-RestMethod "$url/api/orders" -TimeoutSec 5
        break
    } catch {
        if ($attempt -ge 15 -or $Action -eq 'status') { throw }
        Start-Sleep -Seconds 2
    }
}
Write-Host "$url - $($orders.Count) orders"
