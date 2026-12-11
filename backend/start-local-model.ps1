$ErrorActionPreference = 'Stop'
$env:OLLAMA_HOST = '127.0.0.1:11434'
$env:OLLAMA_NO_CLOUD = '1'
$env:OLLAMA_DEBUG_LOG_REQUESTS = '0'

ollama serve
exit $LASTEXITCODE
