import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Check, Plus, Search, Sparkles, Trash2, X } from 'lucide-react';
import { useAuth } from '@/hooks/useAuth';
import { useSubscriptionAccess } from '@/features/subscriptions/access';
import { careerService } from '@/services/careerService';
import { institutionService } from '@/services/institutionService';
import { studentService } from '@/services/studentService';
import { careerIntelligenceService as intelligence, type IntelligenceKind, type ManualExplorationInput, type IntelligenceJob } from '@/services/careerIntelligenceService';
import type { Institution, StudentSubjectAchievement } from '@/types';

type Kind = 'ROADMAP' | 'LEARNING' | 'READINESS';
const examples = ['Software Engineer','Medical Doctor','Civil Engineer','Pilot','Data Scientist','Lawyer','Accountant'];
const skills = ['Python Programming','Software Engineering','Artificial Intelligence','Mathematics','Cybersecurity','Medicine','Accounting'];
const countryOptions = ['Botswana','South Africa','Zimbabwe','Namibia','Zambia','Lesotho','Eswatini','Mozambique','Malawi','Kenya','Nigeria','Ghana','United Kingdom','United States','Canada','Australia','India'];
const labels:Record<Kind,string> = {ROADMAP:'Generate Career Roadmap',LEARNING:'Generate AI Learning Path',READINESS:'Check My Academic Readiness'};
const titles:Record<Kind,string> = {ROADMAP:'Explore a Career Roadmap',LEARNING:'Explore a Learning Path',READINESS:'Check Academic Readiness'};
function useDebounced(value:string) {const [settled,setSettled]=useState(value);useEffect(()=>{const timer=setTimeout(()=>setSettled(value),250);return ()=>clearTimeout(timer);},[value]);return settled;}

export function GenerationModeSelector({value,onChange}: {value:'PROFILE'|'MANUAL';onChange:(mode:'PROFILE'|'MANUAL')=>void}) {
  return <section className="cd-mode-selector"><div><strong>How would you like to explore?</strong><p>Use your saved information or explore independently.</p></div><div role="group" aria-label="Generation mode"><button aria-pressed={value === 'PROFILE'} onClick={()=>onChange('PROFILE')}>Use My Profile</button><button aria-pressed={value === 'MANUAL'} onClick={()=>onChange('MANUAL')}>Explore Manually</button></div></section>;
}

export function ManualCareerExploration({kind,visible,career='',onChooseCareer,careerUnavailable=false}: {kind:Kind;visible:boolean;career?:string;onChooseCareer?:()=>void;careerUnavailable?:boolean}) {
  const {user}=useAuth();const client=useQueryClient();const access=useSubscriptionAccess();
  const [topic,setTopic]=useState(career);
  useEffect(()=>{if(kind==='ROADMAP') {setTopic(career);setHistoryId('');}},[career,kind]);const [country,setCountry]=useState('');const [education,setEducation]=useState('');
  const [knowledge,setKnowledge]=useState('Beginner');const [goal,setGoal]=useState('');const [weeks,setWeeks]=useState(4);
  const [curriculum,setCurriculum]=useState('');const [institution,setInstitution]=useState('');const [category,setCategory]=useState('');
  const [subjects,setSubjects]=useState([{id:crypto.randomUUID(),subject:'',mark:''}]);
  const [historyId,setHistoryId]=useState('');const [savedOnly,setSavedOnly]=useState(false);const [error,setError]=useState('');
  const [confirm,setConfirm]=useState<{id:string;expected:StudentSubjectAchievement[];manual:ManualExplorationInput}|null>(null);
  const dialog=useRef<HTMLDialogElement>(null);
  const pending=useRef<{input:string;key:string}>();
  const query=useDebounced(topic);
  const key=['manual-career-generation',user?.id,kind];
  const enabled=visible && Boolean(user?.id);
  const status=useQuery({queryKey:key,queryFn:()=>intelligence.manualStatus(kind),enabled,retry:false,
    refetchInterval:q=>['QUEUED','RUNNING'].includes(q.state.data?.status || '')?1500:false});
  const history=useQuery({queryKey:['career-intelligence-history',user?.id],queryFn:intelligence.history,enabled});
  const choices=useQuery({queryKey:['manual-career-autocomplete',query,category],queryFn:()=>careerService.list({q:query,industry:category,size:8}),enabled:enabled && query.trim().length>=2 && kind!=='LEARNING'});
  const suggestions=Array.isArray(choices.data)?choices.data:choices.data?.content || [];
  const institutions=useQuery({queryKey:['manual-institutions'],queryFn:async()=>{
    const data=await institutionService.list({size:200});return (Array.isArray(data)?data:data.content || []) as Institution[];
  },enabled:enabled && kind==='READINESS'});
  const current=status.data;
  const restored=useRef('');
  useEffect(()=>{
    if(!current?.manualInput || current.manualInput.topic!==topic || restored.current===topic)return;
    restored.current=topic;
    setCountry(value=>value || current.manualInput!.country || '');
    setEducation(value=>value || current.manualInput!.educationLevel || '');
  },[current?.id,topic]);
  const previous=history.data?.filter(j=>j.kind===kind && j.mode==='MANUAL' && j.manualInput?.topic===topic) || [];
  const selected=historyId ? previous.find(j=>j.id===historyId) : current?.manualInput?.topic===topic && current.result ? current : previous[previous.length-1];
  const result=selected?.result;
  const busy=['QUEUED','RUNNING'].includes(current?.status || '');
  const feature=kind==='LEARNING'?'CAREER_ROADMAP_ADVANCED':kind==='READINESS'?'ACADEMIC_ANALYSIS':'CAREER_ROADMAP_PERSONALISED';
  const allowed=Boolean(access.data?.accessAllowed && access.data.entitlements.includes(feature) && access.data.aiUsage.remaining>0);
  const refresh=()=>{void client.invalidateQueries({queryKey:key});void client.invalidateQueries({queryKey:['career-intelligence-history',user?.id]});void client.invalidateQueries({queryKey:['subscription-access']});};
  useEffect(()=>{if(['SUCCEEDED','FAILED'].includes(current?.status || ''))refresh();},[current?.status,current?.id]);
  useEffect(()=>{if(confirm)dialog.current?.showModal();},[confirm]);
  const generate=useMutation({mutationFn:({input,key:requestKey,regenerate}: {input:ManualExplorationInput;key:string;regenerate:boolean})=>intelligence.generateManual(kind,input,requestKey,regenerate),
    onSuccess:job=>{pending.current=undefined;client.setQueryData(key,job);setHistoryId('');},onSettled:()=>{void client.invalidateQueries({queryKey:['subscription-access']});}});
  const interpretation=useMutation({mutationFn:()=>intelligence.generateManual('INTERPRETATION',{topic},crypto.randomUUID()),onSuccess:()=>{void intent.refetch();},onSettled:()=>{void client.invalidateQueries({queryKey:['subscription-access']});}});
  const intent=useQuery({queryKey:['manual-career-intent',user?.id],queryFn:()=>intelligence.manualStatus('INTERPRETATION'),enabled:false,retry:false,
    refetchInterval:q=>['QUEUED','RUNNING'].includes(q.state.data?.status || '')?1500:false});
  // Poll a user-started intent job without starting another paid request.
  useEffect(()=>{if(!['QUEUED','RUNNING'].includes(intent.data?.status || ''))return;const timer=setTimeout(()=>void intent.refetch(),1500);return ()=>clearTimeout(timer);},[intent.dataUpdatedAt]);
  const progress=useMutation({mutationFn:({id,completed}: {id:string;completed:number[]})=>intelligence.progress(id,completed),onSuccess:refresh});
  const save=useMutation({mutationFn:(id:string)=>intelligence.save(id),onSuccess:refresh});
  const saveCareer=useMutation({mutationFn:(id:string)=>intelligence.saveCareer(id),onSuccess:()=>{refresh();void client.invalidateQueries({queryKey:['me']});}});
  const review=useMutation({mutationFn:async(job:IntelligenceJob)=>{const profile=await studentService.getMe();return {id:job.id!,expected:profile.subjectAchievements || [],manual:job.manualInput!};},onSuccess:setConfirm});
  const importResults=useMutation({mutationFn:(reviewed:NonNullable<typeof confirm>)=>intelligence.importResults(reviewed.id,reviewed.expected),onSuccess:()=>{setConfirm(null);void client.invalidateQueries({queryKey:['me']});}});
  const interpretBusy=interpretation.isPending || ['QUEUED','RUNNING'].includes(intent.data?.status || '');
  function input():ManualExplorationInput {return {topic:topic.trim(),...(kind==='LEARNING'?{knowledgeLevel:knowledge,learningGoal:goal.trim(),studyWeeks:weeks}:{country,educationLevel:education}),...(kind==='READINESS'?{curriculum,institution:institution || undefined,subjects:subjects.map(s=>({subject:s.subject.trim(),mark:Number(s.mark)}))}:{})};}
  function submit(event?:FormEvent,regenerate=false) {
    event?.preventDefault();if(busy || generate.isPending || (kind==='ROADMAP' && careerUnavailable))return;setError('');
    if(kind==='ROADMAP' && onChooseCareer && topic!==career){setError('Choose your career using Change Career.');return;}
    if(!topic.trim()){setError('Enter a career, qualification, subject or skill.');return;}
    if(kind!=='LEARNING' && (!country || !education)){setError('Select your country and education level.');return;}
    if(kind==='LEARNING' && !goal.trim()){setError('Enter a learning objective.');return;}
    if(kind==='READINESS' && (!curriculum || !subjects.length || subjects.some(s=>!s.subject.trim() || s.mark==='' || !Number.isInteger(Number(s.mark)) || Number(s.mark)<0 || Number(s.mark)>100) || new Set(subjects.map(s=>s.subject.trim().toLowerCase())).size!==subjects.length)){setError('Select a curriculum and enter unique subjects with whole-number marks between 0 and 100.');return;}
    const manual=input();const signature=JSON.stringify(manual);
    if(!pending.current || pending.current.input!==signature)pending.current={input:signature,key:crypto.randomUUID()};
    generate.mutate({input:manual,key:pending.current.key,regenerate});
  }
  return <div hidden={!visible} className="cd-manual" aria-label={titles[kind]}>
    <section className="cd-panel"><header><h2>{titles[kind]}</h2><span className="cd-status">Manual exploration</span></header><p>Your education inputs stay separate from your saved profile. Career Roadmap uses your shared career goal.</p>
    {kind==='ROADMAP' && onChooseCareer && <button onClick={onChooseCareer}>Change Career</button>}
    {kind==='ROADMAP' && careerUnavailable && <p role="status">Your goal is being checked or is unavailable. Use Change Career to select an available catalogue career.</p>}
    <form onSubmit={e=>submit(e)}>
      <label htmlFor={`manual-topic-${kind}`}>{kind==='LEARNING'?'What would you like to learn?':kind==='READINESS'?'Career or Qualification':'Search Career'}</label>
      <div className="cd-manual-search"><Search size={17}/><input id={`manual-topic-${kind}`} type="search" maxLength={500} autoComplete="off" list={`manual-suggestions-${kind}`} readOnly={kind==='ROADMAP' && Boolean(onChooseCareer)} value={topic} onChange={e=>setTopic(e.target.value)} placeholder={kind==='LEARNING'?'Enter a career, subject or skill':'Search any career or qualification'}/>{!(kind==='ROADMAP' && onChooseCareer) && <button type="button" aria-label="Clear manual search" onClick={()=>setTopic('')}><X size={15}/></button>}</div>
      <datalist id={`manual-suggestions-${kind}`}>{suggestions.map(c=><option key={c.id} value={c.title}>{c.industry}</option>)}</datalist>
      {kind!=='LEARNING' && !(kind==='ROADMAP' && onChooseCareer) && <><label>Career category<select value={category} onChange={e=>setCategory(e.target.value)}><option value="">All categories</option>{['Technology','Engineering','Health Sciences','Business','Education','Law','Aviation'].map(s=><option key={s}>{s}</option>)}</select></label><div className="cd-manual-suggestions" aria-label="Career suggestions">{suggestions.map(c=><button type="button" key={c.id} onClick={()=>setTopic(c.title)}>{c.title}<small>{c.industry}</small></button>)}</div>{choices.isFetching && <p role="status">Searching the career catalogue…</p>}{choices.isError && <p>Suggestions are unavailable. You can still enter any career.</p>}</>}
      {!(kind==='ROADMAP' && onChooseCareer) && <div className="cd-manual-examples"><strong>Popular searches</strong><div className="cd-actions">{(kind==='LEARNING'?skills:examples).map(s=><button type="button" key={s} onClick={()=>setTopic(s)}>{s}</button>)}</div></div>}
      {!!previous.length && !(kind==='ROADMAP' && onChooseCareer) && <div className="cd-manual-examples"><strong>Recent manual searches</strong><div className="cd-actions">{[...new Set(previous.map(j=>j.manualInput?.topic).filter(Boolean))].slice(-6).reverse().map(s=><button type="button" key={s} onClick={()=>setTopic(s!)}>{s}</button>)}</div></div>}
      {kind==='ROADMAP' && !onChooseCareer && <div className="cd-manual-interpret"><p>Describing an interest rather than a job title? Gemini can suggest possible career titles for you to choose.</p><button type="button" disabled={!topic.trim() || !allowed || interpretBusy} onClick={()=>interpretation.mutate()}><Sparkles size={14}/>{interpretBusy?'Interpreting…':'Interpret my career search with Gemini'}</button>
      {intent.data?.status==='SUCCEEDED' && intent.data.evidence?.careers[0]?.title===topic && <div className="cd-actions">{intent.data.result?.sections.map((s,i)=><button type="button" key={i} onClick={()=>setTopic(s.title)} title={s.description}>Choose {s.title}</button>)}</div>}
      {(interpretation.isError || intent.data?.status==='FAILED') && <p role="alert">{interpretation.error?.message || intent.data?.error}</p>}</div>}
      <div className="cd-manual-fields">{kind!=='LEARNING' ? <><label>Country<select required value={country} onChange={e=>{setCountry(e.target.value);setInstitution('');}}><option value="">Select Country</option>{countryOptions.map(s=><option key={s}>{s}</option>)}</select></label><label>{kind==='READINESS'?'Current Qualification':'Current Education Level'}<select required value={education} onChange={e=>setEducation(e.target.value)}><option value="">Select Level</option>{['Primary School','Junior Secondary','Senior Secondary','Grade 9','Grade 10','Grade 11','Grade 12','School Leaving Certificate','Certificate','Diploma','Bachelor’s Degree','Postgraduate Qualification','Other'].map(s=><option key={s}>{s}</option>)}</select></label></> : <><label>Current Knowledge Level<select value={knowledge} onChange={e=>setKnowledge(e.target.value)}>{['Beginner','Intermediate','Advanced'].map(s=><option key={s}>{s}</option>)}</select></label><label>Study Duration<select value={weeks} onChange={e=>setWeeks(Number(e.target.value))}>{[2,4,8,12,24,52].map(n=><option value={n} key={n}>{n} weeks</option>)}</select></label><label className="cd-wide">Learning Goal<textarea required maxLength={1000} value={goal} onChange={e=>setGoal(e.target.value)} placeholder="What would you like to achieve?"/></label></>}
      {kind==='READINESS' && <><label>University<select value={institution} onChange={e=>setInstitution(e.target.value)}><option value="">Any University</option>{institutions.data?.filter(i=>!i.country || !country || i.country===country).map(i=><option key={i.id} value={i.name}>{i.name}</option>)}</select></label><label>Curriculum / Examination System<select required value={curriculum} onChange={e=>setCurriculum(e.target.value)}><option value="">Select curriculum</option>{['NSC','CAPS','IEB','BGCSE','ZIMSEC','IGCSE','A Levels','IB','Other'].map(s=><option key={s}>{s}</option>)}</select></label></>}
      </div>
      {kind==='READINESS' && <fieldset className="cd-manual-subjects"><legend>Enter Subjects and Marks</legend><p>Enter percentages only. Other grading systems are not converted to NSC or APS. Results are self-reported.</p>{subjects.map((s,i)=><div className="cd-subject-entry" key={s.id}><label>Subject {i+1}<input required maxLength={100} value={s.subject} onChange={e=>setSubjects(rows=>rows.map(r=>r.id===s.id?{...r,subject:e.target.value}:r))}/></label><label>Mark (%)<input required aria-label={`Mark for subject ${i+1}`} type="number" min={0} max={100} step={1} value={s.mark} onChange={e=>setSubjects(rows=>rows.map(r=>r.id===s.id?{...r,mark:e.target.value}:r))}/></label><button type="button" aria-label={`Remove subject ${i+1}`} onClick={()=>setSubjects(rows=>rows.filter(r=>r.id!==s.id))}><Trash2 size={16}/></button></div>)}<button type="button" disabled={subjects.length>=30} onClick={()=>setSubjects(rows=>[...rows,{id:crypto.randomUUID(),subject:'',mark:''}])}><Plus size={16}/> Add Subject</button></fieldset>}
      <div className="cd-actions"><button className="cd-primary" disabled={!allowed || busy || generate.isPending || (kind==='ROADMAP' && careerUnavailable) || !topic || (kind!=='LEARNING' && (!country || !education))}><Sparkles size={15}/>{busy || generate.isPending?'Generating with Gemini…':labels[kind]}</button>{result && <button type="button" disabled={!allowed || busy || generate.isPending || (kind==='ROADMAP' && careerUnavailable)} onClick={()=>submit(undefined,true)}>Regenerate using these inputs</button>}</div>
      {(!topic || (kind!=='LEARNING' && (!country || !education))) && <p>{kind==='ROADMAP'?'Choose a career, country and current education level to generate a roadmap. No saved marks are required.':'Complete the required exploration fields above.'}</p>}
      {!allowed && <p><Link to="/student/subscription">Review subscription access and AI allowance</Link></p>}
      {(error || generate.isError) && <p role="alert" className="cd-error">{error || generate.error?.message}</p>}
    </form></section>
    {busy && <div className="cd-skeleton" role="status">Gemini is preparing and validating your manual exploration. Switching modes preserves your results.</div>}
    {(status.isError || current?.status==='FAILED') && <p role="alert" className="cd-notice">{current?.error || 'Could not load your saved generation.'} <button disabled={busy || generate.isPending || !allowed} onClick={()=>current?.status==='FAILED'?submit(undefined,true):void status.refetch()}>Retry</button></p>}
    <section className="cd-panel"><header><h2>Manual {kind==='LEARNING'?'Learning Plans':kind==='ROADMAP'?'Roadmaps':'Readiness Assessments'}</h2></header>{history.isError && <p role="alert">History could not load. <button onClick={()=>history.refetch()}>Retry history</button></p>}{previous.length ? <><label className="cd-history">Manual generation history<select value={historyId} onChange={e=>setHistoryId(e.target.value)}><option value="">Latest manual exploration</option>{previous.filter(j=>!savedOnly || j.saved).slice().reverse().map(j=><option key={j.id} value={j.id}>{j.manualInput?.topic} · {new Date(j.createdAt!).toLocaleString()}{j.saved?' · Saved':''}</option>)}</select></label>{kind==='LEARNING' && <label><input type="checkbox" checked={savedOnly} onChange={e=>setSavedOnly(e.target.checked)}/> Show saved plans in history</label>}</> : <p>Generate your first manual exploration. Profile-based results remain in Use My Profile.</p>}</section>
    {result && selected?.id && <section className="cd-panel"><header><div><h2>{result.title}</h2><p>Manual input snapshot: {selected.manualInput?.educationLevel} ? {selected.manualInput?.topic}{selected.manualInput?.country?` · ${selected.manualInput.country}`:''}</p></div><button disabled={save.isPending || selected.saved} onClick={()=>save.mutate(selected.id!)}>{selected.saved?'Saved':kind==='LEARNING'?'Save Learning Plan':'Save Exploration'}</button></header>
      <p className="cd-notice">AI guidance, with indicative timelines. Confirm requirements, fees and accreditation using official sources. Admission is not guaranteed.</p><p>{result.summary}</p>{kind==='ROADMAP' && (selected.manualInput?.country!==country || selected.manualInput?.educationLevel!==education) && <p className="cd-notice">These results use the saved education inputs shown above. Generate again to use your edited inputs.</p>}{selected.status==='STALE' && <p className="cd-notice">Official programme evidence has changed. This is a historical snapshot; regenerate before relying on its requirements.</p>}
      {kind==='LEARNING' && <div className="cd-learning-overview"><div><strong>{selected.completedSections?.length || 0} / {result.sections.length} modules completed</strong><progress aria-label="Manual learning progress" value={selected.completedSections?.length || 0} max={result.sections.length}/></div><p>Estimated timing is suggested by Gemini from your requested {selected.manualInput?.studyWeeks} weeks.</p></div>}
      <ol className={kind==='ROADMAP'?'cd-timeline':'cd-learning-modules'}>{result.sections.map((section,i)=><li key={i}><span className="cd-module-number">{i+1}</span><details open={kind!=='LEARNING' || Boolean(selected.completedSections?.includes(i))}><summary>{section.title}{kind==='LEARNING' && <span> · Start / Review</span>}</summary><p>{section.description}</p><ul>{section.activities.map((a,j)=><li key={j}>{a}</li>)}</ul><p className="cd-note">{section.duration}</p>
      {kind==='LEARNING' && <div className="cd-actions"><Link className="cd-primary" to={`/student/learning?section=tutor&topic=${encodeURIComponent(section.title)}&objective=${encodeURIComponent(section.description)}&subject=GENERAL_STUDY_HELP&mode=MANUAL&knowledgeLevel=${encodeURIComponent(selected.manualInput?.knowledgeLevel || '')}`}>Learn With AI Tutor</Link><label><input type="checkbox" disabled={progress.isPending} checked={selected.completedSections?.includes(i) || false} onChange={e=>progress.mutate({id:selected.id!,completed:e.target.checked?[...(selected.completedSections || []),i]:(selected.completedSections || []).filter(n=>n!==i)})}/> Completed module</label></div>}</details></li>)}</ol>
      <div className="cd-chips">{result.skills.map((s,i)=><span key={i}>{s}</span>)}</div>{result.challenges.map((s,i)=><p key={i}>{s}</p>)}
      {kind==='LEARNING' && <Link to="/student/learning?section=resources"><BookOpen size={17}/> Browse EduRite learning resources</Link>}
      {kind!=='LEARNING' && <ManualProgrammeEvidence job={selected}/>}
      {kind==='ROADMAP' && <button disabled={saveCareer.isPending || selected.careerSavedToProfile} onClick={()=>saveCareer.mutate(selected.id!)}>{selected.careerSavedToProfile?'Saved to Career Aspirations':'Save Career to My Profile'}</button>}
      {kind==='READINESS' && <button disabled={review.isPending} onClick={()=>review.mutate(selected)}>Save These Results to My Profile</button>}
    </section>}
    {[progress,save,saveCareer,review,importResults].some(m=>m.isError) && <p role="alert" className="cd-error">{[progress,save,saveCareer,review,importResults].find(m=>m.isError)?.error?.message}</p>}
    {(save.isSuccess || saveCareer.isSuccess || progress.isSuccess || importResults.isSuccess) && <p className="cd-feedback" role="status"><Check size={15}/> {importResults.isSuccess?'Academic results saved after your confirmation.':saveCareer.isSuccess?'Career aspiration saved. Your primary career goal is unchanged.':'Exploration or learning progress saved.'}</p>}
    {confirm && <dialog className="cd-dialog" ref={dialog} aria-label="Confirm academic profile changes" onCancel={()=>setConfirm(null)}><h2>Confirm academic profile changes</h2><p>This will add new subjects and replace matching self-reported results with the manual marks below. Reviewed results are protected. Other subjects and your primary career goal are preserved.</p><table><thead><tr><th>Subject</th><th>Saved result</th><th>Manual result</th></tr></thead><tbody>{confirm.manual.subjects?.map((s,i)=>{const old=confirm.expected.find(r=>r.subjectName.toLowerCase()===s.subject.toLowerCase());return <tr key={i}><td>{s.subject}</td><td>{old?.markPercentage ?? 'Not recorded'}{old?.verified?' (reviewed; retained)':''}</td><td>{s.mark}%</td></tr>;})}</tbody></table><div className="cd-actions"><button disabled={importResults.isPending} onClick={()=>setConfirm(null)}>Cancel</button><button className="cd-primary" disabled={importResults.isPending} onClick={()=>importResults.mutate(confirm)}>Confirm and Save Results</button></div>{importResults.isError && <p role="alert">{importResults.error.message}</p>}</dialog>}
  </div>;
}

function ManualProgrammeEvidence({job}: {job:IntelligenceJob}) {
  return <section aria-label="Verified programme evidence"><h3>Institutions, Requirements and Academic Evidence</h3><p className="cd-notice">{job.evidence?.requirementsNotice || 'Admission requirements could not be verified.'}</p>{job.evidence?.programmes.map(p=><article className="cd-module" key={p.id}><h3>{p.institution} · {p.name}</h3><p>{p.verificationStatus}{p.verifiedAt?` · Last verified ${new Date(p.verifiedAt).toLocaleDateString()}`:''}</p><p>{p.eligibility.status} · Manual results are self-reported. This does not guarantee admission.</p><p>{p.requirements}</p>{p.sourceUrl && /^https?:\/\//.test(p.sourceUrl) && <a href={p.sourceUrl} target="_blank" rel="noreferrer">Official institution source</a>}{p.eligibility.studentAps!=null && p.eligibility.apsRule && <p>Institution-specific APS: {p.eligibility.studentAps}; required {p.eligibility.requiredAps} ({p.eligibility.apsRule})</p>}
    <div className="cd-table-scroll"><table><thead><tr><th>Subject</th><th>Manual Mark</th><th>Required</th><th>Gap</th><th>Status</th></tr></thead><tbody>{p.eligibility.subjects.map((s,i)=><tr key={i}><td>{s.subject}</td><td>{s.studentResult}</td><td>{s.requirement}</td><td>{job.evidence?.readinessMetrics?.find(m=>m.programmeId===p.id)?.percentagePointGaps[i] || 'Unavailable'}</td><td>{s.status} (self-reported)</td></tr>)}</tbody></table></div>{[...p.eligibility.gaps,...p.eligibility.uncheckedConditions].map((g,i)=><p key={i}>{g}</p>)}</article>)}</section>;
}
