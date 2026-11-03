param(
    [string]$BaseUrl = 'http://localhost:8080/api',
    [string]$FrontendUrl = 'http://localhost:5174',
    [switch]$LiveAi
)
$ErrorActionPreference = 'Stop'
# Uses the synthetic journey accounts in the local edurite_journey test database.
function Login([string]$email) {
    $session = Invoke-RestMethod "$BaseUrl/auth/login" -Method Post -ContentType application/json -Body (@{email=$email;password='JourneyFixture-2026!'} | ConvertTo-Json)
    return @{Authorization=('Bearer '+$session.accessToken)}
}
function Api([string]$method,[string]$path,$body=$null,$headers=$script:pro) {
    $options = @{Uri=($BaseUrl+$path);Method=$method;Headers=$headers;TimeoutSec=300}
    if ($null -ne $body) {$options.ContentType='application/json';$options.Body=ConvertTo-Json -InputObject $body -Depth 30 -Compress}
    $result=Invoke-RestMethod @options
    # Windows PowerShell passes REST arrays down the pipeline as one object.
    # Emit their elements so callers can reliably filter a one-item history.
    if ($result -is [array]) {foreach($item in $result) {Write-Output $item}}
    else {Write-Output $result}
}
function Check([bool]$condition,[string]$label) {
    if (!$condition) {throw "FAILED: $label"}
    Write-Output "PASS: $label"
}
function Poll([string]$path) {
    $deadline=(Get-Date).AddMinutes(6)
    do {
        $job=Api GET $path
        if ($job.status -in @('SUCCEEDED','FAILED','STALE')) {return $job}
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "Timed out waiting for $path"
}
$script:pro=Login 'journey-pro@example.test'
$basic=Login 'journey-basic@example.test'
Check ((Invoke-WebRequest $FrontendUrl -UseBasicParsing).StatusCode -eq 200) 'Frontend serves successfully'
$catalogue=Api GET '/careers?size=20'
Check ($catalogue.content.Count -ge 2) 'Career catalogue provides comparison choices'
$career=$catalogue.content[0]
$other=$catalogue.content[1]
$filtered=Api GET ('/careers?industry='+[uri]::EscapeDataString($career.industry))
Check ($filtered.content.Count -gt 0 -and @($filtered.content | Where-Object {$_.industry -notlike ('*'+$career.industry+'*')}).Count -eq 0) 'Industry filter runs on backend catalogue'
Check ((Api GET '/careers?q=ImaginaryCareerNoResults8273').totalElements -eq 0) 'Search returns a real empty state'
$originalSelection=Api GET '/student/career-roadmaps/selection'
$originalSaved=@((Api GET '/student/careers/saved').items)
$originalFavourites=Api GET '/student/career-intelligence/favourites'
$added=@()
try {
    Api PUT '/student/career-roadmaps/selection' @{careerName=$career.title} | Out-Null
    foreach ($item in @($career,$other)) {
        if ($originalSaved -notcontains $item.id) {Api POST "/student/careers/$($item.id)/save" | Out-Null;$added+=$item.id}
    }
    $script:pro=Login 'journey-pro@example.test'
    Check ((Api GET '/student/career-roadmaps/selection').careerName -eq $career.title) 'Career goal persists after login'
    Check ((Api GET '/student/careers/saved').items -contains $career.id) 'Saved careers persist after login'
    Api DELETE "/student/careers/$($career.id)/save" | Out-Null
    Check ((Api GET '/student/careers/saved').items -notcontains $career.id) 'Career removal persists without a server error'
    Api POST "/student/careers/$($career.id)/save" | Out-Null
    Api PUT "/student/career-intelligence/favourites/$($career.id)" @{favourite=$true} | Out-Null
    Check ((Api GET '/student/career-intelligence/favourites').($career.id) -eq $true) 'Favorite flag persists'
    try {Api GET '/student/career-intelligence/favourites' $null $basic | Out-Null;throw 'Basic account unexpectedly accessed premium favorites'}
    catch {Check ([int]$_.Exception.Response.StatusCode -eq 403) 'Backend enforces favorite access for Basic accounts'}
    foreach ($path in @('/courses?size=3','/institutions','/bursaries/search?q=science','/student/opportunities?opportunityType=ALL','/recommendations/me','/student/career-intelligence?kind=ROADMAP','/student/career-intelligence?kind=READINESS','/student/career-intelligence?kind=ROADMAP&mode=MANUAL','/student/career-intelligence/history','/student/career-roadmaps/study-plans','/ai/career-research/history')) {
        Api GET $path | Out-Null;Write-Output "PASS: Read $path"
    }
    if ($LiveAi) {
        $generationFailures=@()
        foreach ($kind in @('ROADMAP','READINESS','COMPARISON')) {
            $request=@{kind=$kind;requestKey=[guid]::NewGuid().ToString()}
            $path='/student/career-intelligence?kind='+$kind
            if ($kind -eq 'COMPARISON') {$request.careerIds=@($career.id,$other.id);$path+='&careerIds='+$career.id+','+$other.id}
            $started=Api POST '/student/career-intelligence' $request
            $job=Poll $path
            if ($job.status -ne 'SUCCEEDED') {$generationFailures+=$kind;Write-Output "FAIL: Live $kind generation: $($job.error)";continue}
            Check ($job.status -eq 'SUCCEEDED') "Live $kind generation"
            Check ($job.result.sections.Count -ge 2) "$kind returns structured actionable sections"
            $retry=Api POST '/student/career-intelligence' $request
            Check ($retry.id -eq $job.id) "$kind repeated request returns the same generation"
        }
        $plan=Api POST '/student/career-roadmaps/study-plans' @{requestKey=[guid]::NewGuid().ToString();careerName=$career.title}
        Check ($plan.steps.Count -ge 4) 'Live learning plan generates and saves'
        Api PUT "/student/career-roadmaps/study-plans/$($plan.id)/progress" @{completedSteps=@(0)} | Out-Null
        $script:pro=Login 'journey-pro@example.test'
        $plans=@(Api GET '/student/career-roadmaps/study-plans')
        Check (($plans | Where-Object id -eq $plan.id).completedSteps -contains 0) 'Learning progress persists after login'
        Api POST '/ai/career-research' @{requestKey=[guid]::NewGuid().ToString()} | Out-Null
        $research=Poll '/ai/career-research'
        Check ($research.status -eq 'SUCCEEDED') 'Discover and Career Match live research succeeds'
        Check ($research.report.careers.Count -gt 0) 'Career research supplies matched careers'
        Check ($generationFailures.Count -eq 0) ('All career intelligence generations succeeded; failed kinds: '+($generationFailures -join ', '))
    }
} finally {
    Api PUT "/student/career-intelligence/favourites/$($career.id)" @{favourite=[bool]$originalFavourites.($career.id)} | Out-Null
    foreach ($id in $added) {Api DELETE "/student/careers/$id/save" | Out-Null}
    if ($originalSelection.careerName) {Api PUT '/student/career-roadmaps/selection' @{careerName=$originalSelection.careerName} | Out-Null}
    else {Api DELETE '/student/career-roadmaps/selection' | Out-Null}
}
Write-Output 'Career Explorer HTTP verification complete; original shortlist and goal restored.'
