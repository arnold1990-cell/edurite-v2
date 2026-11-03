import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router-dom';
import { ArrowRight, Bookmark, BookOpen, BriefcaseBusiness, Check, Compass, GraduationCap, Search, Sparkles, Star, Target, Wallet } from 'lucide-react';
import { useAuth } from '@/hooks/useAuth';
import { studentService } from '@/services/studentService';
import { careerService } from '@/services/careerService';
import { recommendationService } from '@/services/recommendationService';
import { featureModulesService } from '@/services/featureModulesService';
import { careerIntelligenceService, type IntelligenceJob, type IntelligenceKind } from '@/services/careerIntelligenceService';
import { useCareerGuidance, hasGuidanceEvidence } from '@/components/student/guidance/useCareerGuidance';
import { useSubscriptionAccess } from '@/features/subscriptions/access';
import { StudyPlans } from './StudyPlans';
import { GenerationModeSelector, ManualCareerExploration } from './ManualCareerExploration';
import { ExploreCourses, ExploreInstitutions } from '@/components/student/explore/ExploreDirectory';
import { ExploreOpportunities } from './ExploreResources';
import type { Career } from '@/types';
import type { ResearchCareer, ResearchProgramme } from '@/types/careerResearch';
import hero from '@/assets/images/career-explorer-hero.png';
import categoryArt from '@/assets/images/career-category-strip.png';
import './career-development.css';

const tabs = [['discover', 'Discover'], ['career-match', 'Career Match'], ['career-path', 'Career Path'], ['learning-path', 'Learning Path'], ['readiness', 'Academic Readiness'], ['saved', 'Saved Careers']] as const;
const categories = ['Careers', 'Courses', 'Institutions', 'Bursaries', 'Opportunities'];
const popular = ['Technology', 'Engineering', 'Health Sciences', 'Business', 'Education'];
const icons = [BriefcaseBusiness, BookOpen, GraduationCap, Wallet, Compass];
function CareerArtwork({label}: {label:string}) {
  const category = /software|data|technology|program|cyber/i.test(label) ? 0 : /engineer|construction|architect/i.test(label) ? 1 : /health|medic|doctor|nurs|dent|pharmac/i.test(label) ? 2 : /business|account|financ|market|law|manage/i.test(label) ? 3 : /education|teach|train/i.test(label) ? 4 : 0;
  return <div className="cd-art" aria-hidden="true" style={{backgroundImage:`url(${categoryArt})`,backgroundPosition:`${category*25}% center`}}/>;
}
export const careerTabHref = (key: string) => key === 'career-match' ? '/student/career-explorer?section=matches' : `/student/career-explorer?section=${key}`;
function Panel({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return <section className="cd-panel"><header><h2>{title}</h2>{action}</header>{children}</section>;
}
function Notice({ children }: { children: ReactNode }) { return <div className="cd-notice">{children}</div>; }
function Chips({ values }: { values: string[] }) { return <div className="cd-chips">{values.map((s, i) => <span key={`${s}-${i}`}>{s}</span>)}</div>; }
function ProgrammeCards({ programmes }: { programmes: ResearchProgramme[] }) {
  return <div className="cd-programmes">{programmes.length ? programmes.map(p => <article key={p.id}>
    <GraduationCap aria-hidden="true"/><div><h3>{p.institution}</h3><strong>{p.name}</strong><p>{[p.country, p.duration].filter(Boolean).join(' · ')}</p>
    <span className="cd-status">{p.eligibility.status === 'Meets published requirements' ? 'Requirements Met' : p.eligibility.gaps.length ? 'Requirements Not Yet Met' : 'Insufficient Information'}</span>
    <p>{p.verificationStatus}{p.verifiedAt ? ` · Last verified ${new Date(p.verifiedAt).toLocaleDateString()}` : ''}</p>
    <p>{p.requirements || 'Published requirements unavailable.'}</p>
    {p.eligibility.studentAps != null && p.eligibility.requiredAps != null && p.eligibility.apsRule && <p><strong>Programme-specific APS:</strong> Your APS {p.eligibility.studentAps} · Required {p.eligibility.requiredAps}<br/>{p.eligibility.apsRule}</p>}
    {p.sourceUrl && /^https?:\/\//.test(p.sourceUrl) && <a href={p.sourceUrl} target="_blank" rel="noreferrer">Official source <ArrowRight size={12}/></a>}
    <details><summary>Requirements and gaps</summary>{[...p.eligibility.gaps, ...p.eligibility.uncheckedConditions].map((g,i) => <p key={i}>{g}</p>)}</details></div>
  </article>) : <Notice>No verified programme evidence is available for this selection. <Link to="/student/study-options">Explore official institution information</Link>.</Notice>}</div>;
}

function useIntelligence(kind: IntelligenceKind, career: string, ids: string[], enabled: boolean) {
  const { user } = useAuth();
  const client = useQueryClient();
  const key = ['career-intelligence', user?.id, kind, career, [...ids].sort().join(',')];
  const request = useRef<{ scope: string; id: string }>();
  const requestScope = JSON.stringify(key);
  const status = useQuery({ queryKey: key, enabled, queryFn: () => careerIntelligenceService.status(kind, ids), retry: false,
    refetchInterval: q => ['QUEUED','RUNNING'].includes(q.state.data?.status ?? '') ? 1500 : false });
  const mutation = useMutation({ mutationFn: (input: {kind:IntelligenceKind;ids:string[];requestKey:string;refresh:boolean;key:typeof key}) =>
    careerIntelligenceService.generate(input.kind, input.ids, input.requestKey, input.refresh),
  onSuccess: (job,input) => { client.setQueryData(input.key, job); request.current=undefined; },
  onSettled: () => { void client.invalidateQueries({ queryKey: ['subscription-access'] }); } });
  useEffect(()=>{mutation.reset();request.current=undefined;},[requestScope]);
  useEffect(() => {
    if (['SUCCEEDED','FAILED'].includes(status.data?.status ?? '')) {
      void client.invalidateQueries({ queryKey: ['subscription-access'] });
      void client.invalidateQueries({ queryKey: ['career-intelligence-history', user?.id] });
    }
  }, [status.data?.status, status.data?.id, user?.id, client]);
  return { job: status.data, pending: mutation.isPending || ['QUEUED','RUNNING'].includes(status.data?.status ?? ''),
    loading: status.isPending && enabled, error: mutation.error?.message || (status.isError ? 'Saved results could not load.' : status.data?.error),
    generate: () => { if(mutation.isPending || ['QUEUED','RUNNING'].includes(status.data?.status ?? '')) return; if(request.current?.scope !== requestScope) request.current = {scope:requestScope,id:crypto.randomUUID()}; mutation.mutate({kind,ids,requestKey:request.current.id,refresh:Boolean(status.data?.result),key}); }, retry: () => status.refetch() };
}

export function CareerDevelopmentWorkspace() {
  const { user } = useAuth();
  const [params] = useSearchParams();
  const client = useQueryClient();
  const tab = params.get('section') === 'matches' ? 'career-match' : params.get('section') || 'discover';
  const active = tab === 'study-plan' ? 'learning-path' : tabs.some(([key]) => key === tab) ? tab : 'discover';
  const [generationModes,setGenerationModes]=useState<Record<string,'PROFILE'|'MANUAL'>>({});
  const generationMode=generationModes[active] || 'PROFILE';
  const supportsManual=['career-path','learning-path','readiness'].includes(active);
  const manualMode=supportsManual && generationMode==='MANUAL';
  const [query, setQuery] = useState(params.get('q') || '');
  const [search, setSearch] = useState(params.get('q') || '');
  const [category, setCategory] = useState(categories.includes(params.get('category') || '') ? params.get('category')! : 'Careers');
  const [savedQuery, setSavedQuery] = useState('');
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState('All');
  const [industry, setIndustry] = useState('');
  const [compare, setCompare] = useState<string[]>([]);
  const [choosingCareer, setChoosingCareer] = useState(false);
  const goalDialog = useRef<HTMLDialogElement>(null);
  useEffect(()=>{if(choosingCareer) goalDialog.current?.showModal();},[choosingCareer]);
  const [goalSearch, setGoalSearch] = useState('');
  const goalChoices = useQuery({queryKey:['career-goal-search',goalSearch],queryFn:()=>careerService.list({q:goalSearch,size:30}),enabled:choosingCareer});
  const [preview, setPreview] = useState<Career | ResearchCareer>();
  useEffect(() => {
    setQuery(params.get('q') || ''); setSearch(params.get('q') || ''); setPage(0); setIndustry('');
    setCategory(categories.includes(params.get('category') || '') ? params.get('category')! : 'Careers');
  }, [params.get('q'), params.get('category')]);
  const enabled = Boolean(user?.id);
  const profile = useQuery({ queryKey: ['me', user?.id], queryFn: studentService.getMe, enabled });
  const selection = useQuery({ queryKey: ['career-selection', user?.id], queryFn: featureModulesService.selectedCareer, enabled });
  const career = selection.data?.careerName || '';
  const catalogue = useQuery({ queryKey: ['career-discovery', search, industry, page], queryFn: () => careerService.list({ q: search, industry, page, size: 20 }), enabled: active === 'discover' && category === 'Careers' });
  const items = Array.isArray(catalogue.data) ? catalogue.data : catalogue.data?.content || [];
  const goalCatalogue = useQuery({queryKey:['career-goal-record',career],queryFn:()=>careerService.list({q:career,size:20}),enabled:enabled && Boolean(career) && supportsManual});
  const goalItems = Array.isArray(goalCatalogue.data) ? goalCatalogue.data : goalCatalogue.data?.content || [];
  const goalRecord = goalItems.find(item => item.title.toLowerCase() === career.toLowerCase());
  const saved = useQuery({ queryKey: ['career-saved', user?.id], queryFn: async () => Promise.all((await studentService.savedCareers()).map(id => careerService.details(id))), enabled });
  const favourites = useQuery({ queryKey: ['career-favourites', user?.id], queryFn: careerIntelligenceService.favourites, enabled: enabled && active === 'saved' });
  const access = useSubscriptionAccess();
  const matchingEvidence = useQuery({ queryKey: ['career-matching-evidence',user?.id], queryFn: recommendationService.mine,
    enabled: enabled && ['discover','career-match'].includes(active) && Boolean(access.data?.entitlements.includes('PERSONALISED_CAREER_RECOMMENDATIONS')) });
  const scope = JSON.stringify([user?.id, profile.data?.subjectAchievements, profile.data?.interests, profile.data?.skills, profile.data?.careerGoals]);
  const researchBlock = !hasGuidanceEvidence(profile.data,matchingEvidence.data?.inputsUsed) ? 'Add interests, skills, academic results or an assessment to your profile.' : undefined;
  const research = useCareerGuidance(scope, researchBlock);
  const researchHistory = useQuery({ queryKey:['career-research-history',user?.id,research.result?.generatedAt],
    queryFn:careerIntelligenceService.researchHistory,
    enabled:enabled && ['discover','career-match','saved'].includes(active) && Boolean(access.data?.entitlements.includes('PERSONALISED_CAREER_RECOMMENDATIONS')) });
  const [researchSnapshot,setResearchSnapshot] = useState('');
  const report = researchSnapshot ? researchHistory.data?.find(r => r.generatedAt === researchSnapshot) : research.result?.report;
  const matchingCareers = report?.careers.filter(c => !c.suitability.startsWith('Alternative')) || [];
  const alternativeCareers = report?.careers.filter(c => c.suitability.startsWith('Alternative')) || [];
  const kind: IntelligenceKind = active === 'readiness' ? 'READINESS' : active === 'saved' ? 'COMPARISON' : 'ROADMAP';
  const intelligence = useIntelligence(kind, career, active === 'saved' ? compare : [], enabled && !manualMode && (['career-path','readiness'].includes(active) || (active === 'saved' && compare.length >= 2)));
  const history = useQuery({ queryKey: ['career-intelligence-history', user?.id], queryFn: careerIntelligenceService.history, enabled: enabled && ['career-path','readiness','saved'].includes(active) });
  const [historyId,setHistoryId] = useState('');
  useEffect(() => setHistoryId(''), [active, career, compare.join(',')]);
  const profileHistory = history.data?.filter(j => j.kind === kind && j.mode !== 'MANUAL' && (kind === 'COMPARISON' ? j.evidence?.careers.every(c=>compare.includes(c.id)) && j.evidence.careers.length===compare.length : j.evidence?.careers.some(c=>c.title===career))) || [];
  const historical = profileHistory.find(j => j.id === historyId);
  const currentJob = intelligence.job;
  const currentMatches = currentJob?.evidence?.careers.some(c=>c.title===career);
  const job = historical || (currentJob?.status === 'SUCCEEDED' && (kind === 'COMPARISON' || currentMatches) ? currentJob : profileHistory[profileHistory.length-1]);
  const result = job?.status === 'SUCCEEDED' ? job.result : undefined;
  const readiness = job?.evidence?.readinessMetrics?.find(m => m.score != null);
  const readinessProgramme = job?.evidence?.programmes.find(p => p.id === readiness?.programmeId);
  const select = useMutation({ mutationFn: featureModulesService.selectCareer, onSuccess: data => {
    client.setQueryData(['career-selection',user?.id], data);
    void client.invalidateQueries({ queryKey: ['student-career-selection'] });
  } });
  const requested = params.get('career');
  const initialSelection = useRef('');
  useEffect(() => {
    if (!manualMode && requested && selection.isSuccess && requested !== career && initialSelection.current !== requested) {
      initialSelection.current = requested; select.mutate(requested);
    }
  }, [requested, selection.isSuccess, career,manualMode]);
  const save = useMutation({ mutationFn: async ({id,remove}: {id:string;remove:boolean}) => remove ? studentService.unsaveCareer(id) : studentService.saveCareer(id),
    onSuccess: (_, {id,remove}) => { if(remove) setCompare(current => current.filter(value => value !== id)); for (const key of ['career-saved','explore-saved-careers','saved-careers','dashboard','career-favourites']) void client.invalidateQueries({queryKey:[key]}); } });
  const favourite = useMutation({ mutationFn: ({id,value}: {id:string;value:boolean}) => careerIntelligenceService.favourite(id,value), onSuccess: () => client.invalidateQueries({queryKey:['career-favourites',user?.id]}) });
  const isSaved = (id:string) => Boolean(saved.data?.some(c => c.id === id));
  const selectedCareerCard = <SelectedCareer career={career} onChange={()=>setChoosingCareer(true)} saved={goalRecord ? isSaved(goalRecord.id) : undefined} saving={save.isPending || saved.isPending || saved.isError} onSave={goalRecord ? () => save.mutate({id:goalRecord.id,remove:isSaved(goalRecord.id)}) : undefined}/>;
  const choose = (item: Career | ResearchCareer) => { select.mutate(item.title); setPreview(undefined); setChoosingCareer(false); };
  const filteredSaved = saved.data?.filter(c => c.title.toLowerCase().includes(savedQuery.trim().toLowerCase()) && (filter !== 'Favorites' || favourites.data?.[c.id]) && (filter !== 'Compare' || compare.includes(c.id))) || [];
  const cards = (careers: (Career | ResearchCareer)[]) => <div className="cd-career-grid">{careers.map(c => <article className="cd-career-card" key={c.id}>
    <CareerArtwork label={c.title}/><div><span className="cd-eyebrow">{'category' in c ? c.category : c.industry}</span><h3>{c.title}</h3>
    <p>{'explanation' in c ? c.explanation : c.description}</p>{'suitability' in c && <span className="cd-status">{c.suitability}</span>}
    <div className="cd-actions"><button onClick={() => setPreview(c)}>View details</button><button aria-label={`${isSaved(c.id) ? 'Unsave' : 'Save'} ${c.title}`} disabled={save.isPending || saved.isPending || saved.isError} onClick={() => save.mutate({id:c.id,remove:isSaved(c.id)})}><Bookmark size={14}/>{isSaved(c.id) ? 'Saved' : 'Save'}</button><button disabled={select.isPending} onClick={() => choose(c)}>{career === c.title ? <Check size={14}/> : <Target size={14}/>}Set goal</button></div></div>
  </article>)}</div>;
  const neededFeature = active === 'readiness' ? 'ACADEMIC_ANALYSIS' : active === 'career-path' ? 'CAREER_ROADMAP_PERSONALISED' : 'PERSONALISED_CAREER_RECOMMENDATIONS';
  const generationAllowed = access.data?.accessAllowed && access.data.entitlements.includes(neededFeature) && (access.data?.aiUsage.remaining ?? 0) > 0;
  const generation = (label: string, detail: string, shared = false, blocked?: string) => <section className="cd-generation">
    <div className="cd-generation-icon"><Sparkles size={23}/></div><div><h2>{label}</h2><p>{detail}</p></div>
    <button className="cd-primary" disabled={!generationAllowed || Boolean(blocked) || (shared ? research.isPending || Boolean(researchBlock) : intelligence.pending || selection.isPending || selection.isError)} onClick={() => { if(shared) {setResearchSnapshot('');void research.generate();} else {setHistoryId(''); intelligence.generate();}}}><Sparkles size={15}/>{(shared ? research.isPending : intelligence.pending) ? 'Generating…' : !shared && result ? 'Regenerate' : !shared && intelligence.job?.status==='FAILED' ? 'Retry generation' : label}</button>
    {blocked && <p className="cd-wide">{blocked} <Link to="/student/profile?section=academic">Update education details</Link></p>}{shared && researchBlock && <p className="cd-wide">{researchBlock} <Link to="/student/profile?section=interests">Update profile</Link></p>}
    {!generationAllowed && <p className="cd-wide">{access.isPending ? 'Checking AI access…' : <Link to="/student/subscription">Review subscription access and remaining AI interactions</Link>}</p>}
    {(shared ? research.isPending : intelligence.pending) && <p className="cd-wide" role="status">{shared ? research.stage || 'Preparing your personalised recommendations…' : 'Preparing and validating your guidance. You can return to this page while it runs.'}</p>}
    {(shared ? research.error : intelligence.error) && <p className="cd-wide cd-error" role="alert">{shared ? research.error : intelligence.error} <button disabled={!generationAllowed || Boolean(blocked) || intelligence.pending} onClick={() => shared ? void research.retry() : intelligence.generate()}>Retry generation</button></p>}
  </section>;
  const historyPicker = <>{!!profileHistory.length && <label className="cd-history">Generation history <select value={historyId} onChange={e => setHistoryId(e.target.value)}><option value="">Current selection</option>{profileHistory.map(j => <option key={j.id} value={j.id}>{j.evidence?.careers.map(c => c.title).join(' / ')} · {new Date(j.createdAt!).toLocaleString()}</option>)}</select></label>}{historical && <Notice>Historical snapshot. Student results and official requirements may have changed.</Notice>}{intelligence.job?.status === 'STALE' && <Notice>Your profile, career selection or programme evidence changed. Generate fresh guidance. Earlier results remain in history.</Notice>}</>;
  return <div className="cd-workspace">
    <div className="cd-heading"><div><h1>Career Explorer</h1><p>Explore your possibilities. Build your future.</p></div>{career && <span className="cd-goal"><Target size={15}/> {career}</span>}</div>
    <nav className="cd-tabs" aria-label="Career Explorer">{tabs.map(([key,label]) => <Link key={key} aria-current={active === key ? 'page' : undefined} to={careerTabHref(key)}>{label}</Link>)}</nav>
    {supportsManual && <GenerationModeSelector value={generationMode} onChange={mode=>setGenerationModes(old=>({...old,[active]:mode}))}/>}
    {supportsManual && <ManualCareerExploration careerUnavailable={Boolean(career) && (goalCatalogue.isPending || goalCatalogue.isError || !goalRecord)} career={career} onChooseCareer={()=>setChoosingCareer(true)} key={`${user?.id}-${active}`} kind={active==='learning-path'?'LEARNING':active==='readiness'?'READINESS':'ROADMAP'} visible={manualMode}/>}
    {!manualMode && profile.isPending && <div className="cd-skeleton" role="status">Loading your student profile…</div>}
    {!manualMode && profile.isError && <Notice>Your profile could not load. <button onClick={() => profile.refetch()}>Retry profile</button></Notice>}
    {!manualMode && selection.isError && <Notice>Your selected career could not load. <button onClick={() => selection.refetch()}>Retry selection</button></Notice>}
    {(select.isError || save.isError || favourite.isError) && <p className="cd-error" role="alert">{select.error?.message || save.error?.message || favourite.error?.message}</p>}
    {select.isSuccess && <p className="cd-feedback" role="status">Career goal saved. Your other career pages use this selection.</p>}
    {save.isSuccess && <p className="cd-feedback" role="status">Saved careers updated.</p>}
    {['discover','career-match'].includes(active) && Boolean(researchHistory.data?.length) && <label className="cd-history">Career research history<select value={researchSnapshot} onChange={e=>setResearchSnapshot(e.target.value)}><option value="">Current profile results</option>{researchHistory.data?.map(r=><option key={r.generatedAt} value={r.generatedAt}>{new Date(r.generatedAt).toLocaleString()}</option>)}</select></label>}
    {researchSnapshot && <Notice>Historical career research snapshot. Profile evidence and programme requirements may have changed.</Notice>}
    {active === 'discover' && <>
      <section className="cd-hero"><img src={hero} alt="Students planning their education and future careers"/><div><h2>Explore. Discover.<br/>Find <em>Your Path.</em></h2><p>Discover careers that match your interests, strengths and subjects. Find the courses, institutions and opportunities to get there.</p>
      <form onSubmit={e => {e.preventDefault();setSearch(query);setPage(0);}}><Search size={18}/><input aria-label="Search careers, courses, institutions and opportunities" type="search" placeholder="Search careers, courses, institutions…" value={query} onChange={e => setQuery(e.target.value)}/><button className="cd-primary">Search</button></form></div></section>
      <div className="cd-categories">{categories.map((c,i) => { const Icon=icons[i]; return <button key={c} aria-pressed={category === c} onClick={() => setCategory(c)}><Icon size={29}/>{c}</button>; })}</div>
      {category === 'Careers' && <><Panel title="Popular Career Categories" action={<button onClick={() => {setSearch('');setQuery('');setIndustry('');setPage(0);}}>View all</button>}><div className="cd-popular">{popular.map(name => <button key={name} aria-pressed={industry === name} onClick={() => {setQuery('');setSearch('');setIndustry(name);setPage(0);}}><CareerArtwork label={name}/><strong>{name}</strong><small>Explore careers <ArrowRight size={11}/></small></button>)}</div></Panel>
      <Panel title={search ? `Career results for “${search}”` : industry ? `${industry} Careers` : 'Explore Careers'} action={<select aria-label="Filter by industry" value={industry} onChange={e => {setIndustry(e.target.value);setPage(0);}}><option value="">All industries</option>{[...new Set([...popular,industry,...items.map(c => c.industry)].filter(Boolean))].sort().map(s => <option key={s}>{s}</option>)}</select>}>
      {catalogue.isPending && <div className="cd-skeleton" role="status">Searching careers…</div>}{catalogue.isError && <Notice>Career search failed. <button onClick={() => catalogue.refetch()}>Retry search</button></Notice>}
      {cards(items)}{!catalogue.isPending && !catalogue.isError && !items.length && <Notice>No careers found. Try a different search or industry.</Notice>}
      {catalogue.data && !Array.isArray(catalogue.data) && catalogue.data.totalPages > 1 && <div className="cd-actions"><button disabled={!page} onClick={() => setPage(page-1)}>Previous</button><span>Page {page+1} of {catalogue.data.totalPages}</span><button disabled={page+1 >= catalogue.data.totalPages} onClick={() => setPage(page+1)}>Next</button></div>}</Panel></>}
      {category === 'Courses' && <ExploreCourses query={search}/>}{category === 'Institutions' && <ExploreInstitutions query={search}/>}
      {['Bursaries','Opportunities'].includes(category) && <ExploreOpportunities query={search} fundingOnly={category === 'Bursaries'} expanded/>}
      {generation('Discover Careers With AI','Explore recommendations informed by your saved interests and academic evidence.',true)}
      {report && <Panel title="AI Recommended Careers" action={<Link to="/student/career-match">Understand your matches <ArrowRight size={14}/></Link>}>{cards(report.careers.slice(0,3))}</Panel>}
    </>}
    {active === 'career-match' && <>
      {generation('Generate My Career Matches','Explore how your interests, strengths, assessment and academics relate to careers.',true)}
      {report && <><div className="cd-columns"><Panel title="Your Career Match Results"><p>{report.interpretation.assessment}</p>{cards(matchingCareers.slice(0,1))}<p className="cd-note">{report.rankingMethod}</p>{matchingCareers.length ? <Link className="cd-primary" to={`${careerTabHref('career-path')}&career=${encodeURIComponent(matchingCareers[0].title)}`}>View Career Path <ArrowRight size={14}/></Link> : <Notice>No aligned careers in this report. Explore the alternatives below or update your profile.</Notice>}</Panel>
      <Panel title="Your Strengths"><Chips values={[...report.academic.skills,...report.academic.interests]}/>{report.academic.relativeStrengths.map(s => <div className="cd-strength" key={s.subjectName}><span>{s.subjectName}</span><strong>{s.markPercentage}%</strong><progress aria-label={`${s.subjectName} recorded mark`} max={100} value={s.markPercentage ?? 0}/></div>)}<Link to="/student/career-match?step=assessment">Explore your strengths with an assessment</Link></Panel></div>
      <Panel title="Top Matching Careers">{cards(matchingCareers.slice(1))}</Panel><Panel title="Alternative Careers You May Consider">{alternativeCareers.length ? cards(alternativeCareers) : <p>No additional career alternatives in your current saved matches. Explore other industries in Discover.</p>}<p>{report.interpretation.researchSummary}</p><p>Explore other industries in Discover. Programme alternatives based on your saved evidence:</p><ProgrammeCards programmes={report.alternativePathways}/></Panel><Notice>Career suitability describes evidence alignment. It does not measure admission eligibility. Numeric match scores are unavailable when the evidence does not support a calibrated percentage.</Notice></>}
    </>}
    {active === 'career-path' && !manualMode && <>
      {selectedCareerCard}{generation('Generate My Career Roadmap','Build a professional route from your current school level to your chosen career.',false,!career ? 'Choose a career using Change Career above.' : profile.isPending ? 'Loading your profile.' : profile.isError ? 'Retry loading your profile or use Explore Manually.' : !profile.data?.selectedGrade ? 'Add your current grade to your profile, or use Explore Manually.' : goalCatalogue.isPending ? 'Checking your career goal.' : goalCatalogue.isError ? 'Career catalogue unavailable. Retry by using Change Career.' : !goalRecord ? 'This career is no longer available. Choose another using Change Career.' : undefined)}{historyPicker}
      {result && <nav className="cd-path-tabs" aria-label="Career path sections"><a href="#cd-roadmap">Overview &amp; Roadmap</a><a href="#cd-qualifications">Qualifications &amp; Universities</a><Link to={careerTabHref('learning-path')}>Learning Path</Link><Link to="/student/career-explorer?section=discover&category=Opportunities">Opportunities</Link></nav>}
      <div id="cd-roadmap">
      {result && <div className="cd-columns"><Panel title="Your Career Roadmap"><p className="cd-notice">AI guidance with indicative timelines. Confirm admissions, fees and accreditation with official sources below; admission is not guaranteed.</p>{currentJob?.status !== 'SUCCEEDED' && <p>Showing your last successful roadmap. Review its saved inputs before relying on it.</p>}<p>{result.summary}</p><ol className="cd-timeline">{result.sections.map((s,i) => <li key={i}><span>{i+1}</span><details open={i === 0}><summary>{s.title}{i === 0 && <small>Start here</small>}</summary><p>{s.description}</p><ul>{s.activities.map((a,j) => <li key={j}>{a}</li>)}</ul>{s.duration && <p className="cd-note">Estimated duration: {s.duration}</p>}</details></li>)}</ol></Panel><aside><Panel title="Key Information">{job?.evidence?.careers.map(c=><div key={c.id}><h3>{c.title}</h3><p>{c.description}</p><p>Industry: {c.industry || 'Not recorded'}</p><p>Qualification: {c.qualificationLevel || 'Review verified programme options below'}</p></div>)}</Panel><Panel title="Skills Needed"><Chips values={result.skills}/></Panel><Panel title="Planning Considerations">{result.challenges.map((s,i) => <p key={i}>{s}</p>)}</Panel></aside></div>}
      </div>{result && <div id="cd-qualifications"><Panel title="Qualifications and Institutions"><ProgrammeCards programmes={job?.evidence?.programmes || []}/></Panel></div>}
    </>}
    {active === 'learning-path' && !manualMode && <>{selectedCareerCard}<StudyPlans careerName={career} programmeId={selection.data?.programmeId || undefined}/></>}
    {active === 'readiness' && !manualMode && <>
      {selectedCareerCard}{generation('Assess My Academic Readiness','Compare saved results with verified qualification requirements, with AI explaining the gaps.',false,!career ? 'Choose a career using Change Career above.' : profile.isPending ? 'Loading your profile.' : profile.isError ? 'Retry loading your profile or use Explore Manually.' : !profile.data?.selectedGrade ? 'Add your current grade to your profile, or use Explore Manually.' : goalCatalogue.isPending ? 'Checking your career goal.' : goalCatalogue.isError ? 'Career catalogue unavailable. Retry by using Change Career.' : !goalRecord ? 'This career is no longer available. Choose another using Change Career.' : undefined)}{historyPicker}
      <div className="cd-actions"><Link to="/student/profile?section=academic">Update Academic Results</Link><Link to={careerTabHref('learning-path')}>Improve With Learning Path</Link><a href="#cd-eligibility">View Eligible Programmes</a></div>
      {result && <><div className="cd-columns"><Panel title="Academic Readiness"><div className="cd-readiness"><GraduationCap size={44}/><h3>{readiness?.score != null ? `${readiness.score}% of published conditions met` : 'Evidence-based assessment'}</h3>{readinessProgramme && <p>{readinessProgramme.institution} · {readinessProgramme.name}</p>}{readiness && <p className="cd-note">{readiness.methodology}</p>}</div><p>{result.summary}</p><Notice>Readiness percentages are unavailable until complete, comparable requirements and reviewed results support a score. Meeting published minimum requirements does not guarantee admission.</Notice></Panel><Panel title="Subject Requirements"><div className="cd-table-scroll"><table><thead><tr><th>Programme / Subject</th><th>Your Result</th><th>Required</th><th>Gap</th><th>Status</th></tr></thead><tbody>{(job?.evidence?.programmes || []).flatMap(p => p.eligibility.subjects.map((s,i) => <tr key={`${p.id}-${i}`}><td><small>{p.name}</small>{s.subject}</td><td>{s.studentResult}</td><td>{s.requirement}</td><td>{job?.evidence?.readinessMetrics?.find(m => m.programmeId === p.id)?.percentagePointGaps[i] || 'Unavailable'}</td><td>{s.status}{!s.reviewed && ' · Review needed'}</td></tr>))}</tbody></table></div>{!job?.evidence?.programmes.some(p => p.eligibility.subjects.length) && <Notice>No comparable verified subject thresholds are currently available.</Notice>}</Panel></div>
      <div id="cd-eligibility"><Panel title="University Eligibility"><ProgrammeCards programmes={job?.evidence?.programmes || []}/></Panel></div><Panel title="Academic Gap Analysis and Improvement Priorities">{result.sections.map((s,i) => <article className="cd-module" key={i}><h3>{s.title}</h3><p>{s.description}</p><ul>{s.activities.map((a,j) => <li key={j}>{a}</li>)}</ul></article>)}</Panel></>}
    </>}
    {active === 'saved' && <>
      <Panel title="My Saved Careers" action={<a className="cd-primary" href="#cd-compare">Compare Selected ({compare.length})</a>}><p>Manage your shortlist and compare up to three careers.</p><div className="cd-saved-toolbar"><div className="cd-actions">{['All','Favorites','Compare'].map(f => <button aria-pressed={filter === f} key={f} onClick={() => setFilter(f)}>{f} ({f === 'All' ? saved.data?.length || 0 : f === 'Compare' ? compare.length : saved.data?.filter(c => favourites.data?.[c.id]).length || 0})</button>)}</div><input type="search" aria-label="Search saved careers" placeholder="Search your saved careers…" value={savedQuery} onChange={e => setSavedQuery(e.target.value)}/></div>
      {saved.isPending && <div className="cd-skeleton" role="status">Loading saved careers…</div>}{saved.isError && <Notice>Saved careers could not load. <button onClick={() => saved.refetch()}>Retry</button></Notice>}
      {favourites.isError && <Notice>Favorites could not load. <button onClick={() => favourites.refetch()}>Retry favorites</button></Notice>}
      <div className="cd-saved-grid">{filteredSaved.map(c => <article className="cd-saved-card" key={c.id}>
      <div className="cd-saved-select"><input aria-label={`Compare ${c.title}`} type="checkbox" checked={compare.includes(c.id)} disabled={!compare.includes(c.id) && compare.length >= 3} onChange={e => setCompare(e.target.checked ? [...compare,c.id] : compare.filter(id => id !== c.id))}/><button aria-label={`Favorite ${c.title}`} aria-pressed={Boolean(favourites.data?.[c.id])} disabled={favourite.isPending || favourites.isPending || favourites.isError} onClick={() => favourite.mutate({id:c.id,value:!favourites.data?.[c.id]})}><Star size={17} fill={favourites.data?.[c.id] ? 'currentColor' : 'none'}/></button></div>
      <div className="cd-saved-copy"><CareerArtwork label={c.title}/><div><h3>{c.title}</h3><p>{c.industry}</p><small>{report?.careers.find(r => r.id === c.id)?.suitability || 'No current match assessment'}</small></div></div>
      <div className="cd-actions"><button onClick={() => setPreview(c)}>View Career</button><button disabled={save.isPending} onClick={() => save.mutate({id:c.id,remove:true})}>Remove</button><button disabled={select.isPending} onClick={() => choose(c)}>{career === c.title ? 'Primary Goal' : 'Set Primary Goal'}</button></div></article>)}<Link className="cd-empty-card" to={careerTabHref('discover')}><Compass size={30}/><strong>Explore More Careers</strong><span>Discover and save more careers that interest you.</span></Link></div>
      {!saved.isPending && !saved.isError && Boolean(saved.data?.length) && !filteredSaved.length && <Notice>No saved careers match this search or filter. <button onClick={() => {setSavedQuery('');setFilter('All');}}>Show all saved careers</button></Notice>}
      {!saved.isPending && !saved.isError && !saved.data?.length && <Notice>Your shortlist starts here. Save a career from Discover or Career Match.</Notice>}</Panel>
      <div id="cd-compare">{generation('Compare Selected Careers With AI','Understand responsibilities, pathways and personal tradeoffs using your saved profile.',false,compare.length < 2 ? 'Select two or three saved careers to compare.' : undefined)}</div>{historyPicker}
      {result && <Panel title={result.title}><p>{result.summary}</p><div className="cd-comparison-grid">{result.sections.map((s,i) => <article key={i}><h3>{s.title}</h3><p>{s.description}</p><ul>{s.activities.map((a,j) => <li key={j}>{a}</li>)}</ul></article>)}</div><Chips values={result.skills}/>{result.challenges.map((s,i) => <p key={i}>{s}</p>)}</Panel>}
    </>}
    {choosingCareer && <dialog ref={goalDialog} className="cd-dialog" onCancel={()=>setChoosingCareer(false)} aria-label="Choose career goal"><h2>Choose your career goal</h2><input autoFocus type="search" aria-label="Search career goals" value={goalSearch} onChange={e=>setGoalSearch(e.target.value)}/><button onClick={()=>setChoosingCareer(false)}>Close selector</button>{goalChoices.isPending && <p role="status">Searching careers?</p>}{goalChoices.isError && <p role="alert">Could not load careers. <button onClick={()=>goalChoices.refetch()}>Retry search</button></p>}{(Array.isArray(goalChoices.data)?goalChoices.data:goalChoices.data?.content || []).map(c=><button key={c.id} disabled={select.isPending} onClick={()=>choose(c)}>{c.title}</button>)}{goalChoices.isSuccess && !(Array.isArray(goalChoices.data)?goalChoices.data:goalChoices.data?.content || []).length && <p>No careers found. Try another search.</p>}</dialog>}
    {preview && <div className="cd-modal-backdrop" onClick={() => setPreview(undefined)}><CareerPreview item={preview} close={() => setPreview(undefined)} choose={() => choose(preview)}/></div>}
  </div>;
}
function SelectedCareer({career,saved,saving,onSave,onChange}: {career:string;onChange:()=>void;saved?:boolean;saving:boolean;onSave?:()=>void}) { return <section className="cd-selected"><CareerArtwork label={career}/><div><h2>{career || 'Choose your career goal'}</h2><p>Your shared goal for your roadmap, learning and academic readiness.</p></div><div className="cd-selected-actions"><button onClick={onChange}>Change Career</button>{onSave && <button disabled={saving} onClick={onSave} aria-label={`${saved ? 'Unsave' : 'Save'} ${career}`}><Bookmark size={15} fill={saved ? 'currentColor' : 'none'}/>{saved ? 'Saved' : 'Save Career'}</button>}</div></section>; }
function CareerPreview({item,close,choose}: {item:Career|ResearchCareer;close:()=>void;choose:()=>void}) {
  const ref=useRef<HTMLDialogElement>(null);
  useEffect(() => {ref.current?.showModal();},[]);
  return <dialog ref={ref} className="cd-dialog" onCancel={close} onClick={e => {e.stopPropagation();if(e.target === e.currentTarget) {const bounds=e.currentTarget.getBoundingClientRect();if(e.clientX < bounds.left || e.clientX > bounds.right || e.clientY < bounds.top || e.clientY > bounds.bottom) close();}}} aria-label={`${item.title} details`}><button className="cd-dialog-close" onClick={close} aria-label="Close career details">×</button><CareerArtwork label={item.title}/><h2>{item.title}</h2><p>{item.description}</p>{'explanation' in item && <><p>{item.explanation}</p><h3>Relevant strengths</h3><Chips values={item.strengths}/><h3>Potential challenges</h3>{item.improvementAreas.map((s,i) => <p key={i}>{s}</p>)}<h3>Qualifications</h3><Chips values={item.qualifications}/></>}<button className="cd-primary" onClick={choose}>Use as my career goal</button><Link onClick={close} to={`${careerTabHref('career-path')}&career=${encodeURIComponent(item.title)}`}>Open Career Path</Link></dialog>;
}
