import { useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { studyPlanService } from '@/services/studyPlanService';
import { studentService } from '@/services/studentService';
import { useAuth } from '@/hooks/useAuth';
import { useSubscriptionAccess } from '@/features/subscriptions/access';
import { Link } from 'react-router-dom';
import { BookOpen, Sparkles, Target } from 'lucide-react';

export function StudyPlans({ careerName, programmeId }: { careerName: string; programmeId?: string }) {
  const client = useQueryClient();
  const { user } = useAuth();
  const access = useSubscriptionAccess();
  const history = useQuery({ queryKey: ['study-plans', user?.id], queryFn: studyPlanService.history, enabled: Boolean(user?.id) });
  const profile = useQuery({ queryKey: ['me', user?.id], queryFn: studentService.getMe, enabled: Boolean(user?.id) });
  const [selectedId, setSelectedId] = useState('');
  const [view,setView] = useState('Study Plan');
  const [started,setStarted] = useState('');
  const pending = useRef<{ requestKey: string; careerName: string; programmeId?: string }>();
  const selected = history.data?.find(plan => plan.id === selectedId && plan.careerName === careerName) ?? history.data?.find(plan => plan.careerName === careerName);
  const generate = useMutation({
    mutationFn: () => {
      if (!pending.current || pending.current.careerName !== careerName || pending.current.programmeId !== programmeId) pending.current = { requestKey: crypto.randomUUID(), careerName, programmeId };
      return studyPlanService.generate(pending.current);
    },
    onSuccess: plan => { pending.current = undefined; setSelectedId(plan.id); void client.invalidateQueries({ queryKey: ['study-plans',user?.id] }); },
    onSettled: () => client.invalidateQueries({ queryKey: ['subscription-access'] }),
  });
  const progress = useMutation({
    mutationFn: ({ id, completed }: { id: string; completed: number[] }) => studyPlanService.progress(id, completed),
    onSuccess: () => client.invalidateQueries({ queryKey: ['study-plans',user?.id] }),
  });
  const count = selected?.completedSteps.length ?? 0;
  const total = selected?.steps.length ?? 0;
  const percentage = total ? Math.round(count / total * 100) : 0;
  const tutorHref = (title: string, objective: string) => `/student/learning?section=tutor&topic=${encodeURIComponent(title)}&objective=${encodeURIComponent(objective)}&grade=${encodeURIComponent(profile.data?.selectedGrade || '')}&subject=GENERAL_STUDY_HELP`;
  return <section className="cd-learning" aria-label="Personalized learning path">
    <header className="cd-heading"><div><h2>Your Personalized Learning Path</h2><p>Build the knowledge and skills you need for your chosen career.</p></div><button className="cd-primary" disabled={!careerName || generate.isPending || !access.data?.accessAllowed || !access.data.entitlements.includes('CAREER_ROADMAP_ADVANCED') || access.data.aiUsage.remaining <= 0} onClick={() => generate.mutate()}><Sparkles size={15}/>{generate.isPending ? 'Generating and saving…' : 'Generate My Learning Plan'}</button></header>
    {!careerName && <p>Choose a career in Discover to generate a plan.</p>}
    <p>Uses your saved grade, subjects, marks and earlier learning progress. <Link to="/student/profile?section=academic">Update Academic Results</Link>. New generations preserve your previous plans and completed goals.</p>
    {generate.isError && <p role="alert" className="cd-error">{generate.error.message} <button disabled={generate.isPending} onClick={() => generate.mutate()}>Retry learning plan</button></p>}
    {generate.isPending && <div className="cd-skeleton" role="status">Preparing a personalized learning plan. Your previous progress is safe.</div>}
    <div className="cd-learning-overview"><div><Target size={20}/><span>Career Goal</span><strong>{careerName || 'No career selected'}</strong></div><div><BookOpen size={20}/><span>Current Grade</span><strong>{profile.data?.selectedGrade || 'Add your current grade to your profile'}</strong></div><div><span>Overall Progress</span><strong>{selected ? `${percentage}% · ${count} / ${total} activities completed` : 'Generate a plan to begin'}</strong>{selected && <progress value={count} max={total} aria-label="Completed learning activities"/>}</div></div>
    {history.isPending && <div className="cd-skeleton" role="status">Loading saved learning plans…</div>}
    {history.isError && <p role="alert">Could not load your plans. <button onClick={() => history.refetch()}>Retry</button></p>}
    {!!history.data?.length && <label className="cd-history">Learning plan history<select value={selected?.id || ''} onChange={e => setSelectedId(e.target.value)}>{!selected && <option value="">No plan for the current career</option>}{history.data.filter(p => p.careerName === careerName).map(plan => <option value={plan.id} key={plan.id}>{plan.careerName} · {new Date(plan.createdAt).toLocaleString()}</option>)}</select></label>}
    {!history.isPending && !history.isError && !selected && <div className="cd-notice">Create your first learning plan for {careerName || 'your career goal'}. Your weekly objectives, activities and resources will appear after generation.</div>}
    {selected?.stale && <p role="status" className="cd-notice">Your saved profile changed or this historical plan has no input snapshot. Review it before continuing or generate an updated plan. Completed activities are preserved.</p>}
    {selected && <><nav className="cd-learning-tabs" aria-label="Learning views">{['Study Plan','Subjects','Skills Development','Learning Resources','Progress'].map(v => <button aria-pressed={view === v} key={v} onClick={() => setView(v)}>{v}</button>)}</nav>
      <div className="cd-columns"><div>
      {view === 'Study Plan' && <><h3>Weekly Study Plan</h3><p>Your recommended learning sequence. Complete each activity when you have finished it.</p><ol className="cd-learning-modules">{selected.steps.map((step,index) => <li key={index}><span className="cd-module-number">{String(index+1).padStart(2,'0')}</span><div><h3>{step.title}</h3><p>{step.focus}</p><button aria-expanded={started === `${selected.id}-${index}`} onClick={() => setStarted(started === `${selected.id}-${index}` ? '' : `${selected.id}-${index}`)}>{selected.completedSteps.includes(index) ? 'Review activity' : 'Start'}</button>
      {started === `${selected.id}-${index}` && <div><ul>{step.actions.map((a,i) => <li key={i}>{a}</li>)}</ul><div className="cd-actions"><Link className="cd-primary" to={tutorHref(step.title,step.focus)}>Learn With AI Tutor</Link><label><input type="checkbox" disabled={progress.isPending} checked={selected.completedSteps.includes(index)} onChange={e => progress.mutate({id:selected.id,completed:e.target.checked ? [...selected.completedSteps,index] : selected.completedSteps.filter(i => i !== index)})}/> Completed activity</label></div></div>}</div></li>)}</ol></>}
      {view === 'Subjects' && <><h3>Your Recorded Subject Results</h3>{profile.data?.subjectAchievements?.map(s => <div className="cd-strength" key={s.subjectName}><span>{s.subjectName}</span><strong>{s.markPercentage != null ? `${s.markPercentage}%` : `Level ${s.achievementLevel ?? 'unavailable'}`}</strong>{s.markPercentage != null && <progress value={s.markPercentage} max={100} aria-label={`${s.subjectName} recorded result`}/>}</div>)}<p>These are academic results. Learning progress is tracked through completed activities.</p></>}
      {view === 'Skills Development' && <><h3>Skills Development Activities</h3>{selected.steps.map((s,i) => <article className="cd-module" key={i}><h3>{s.title}</h3><p>{s.focus}</p><ul>{s.actions.map((a,j) => <li key={j}>{a}</li>)}</ul><span>{selected.completedSteps.includes(i) ? 'Activity completed' : 'Activity not completed'}</span></article>)}</>}
      {view === 'Learning Resources' && <><h3>Resources for Your Learning Objectives</h3>{selected.steps.map((s,i) => <article className="cd-module" key={i}><h3>{s.title}</h3><p>{s.focus}</p><Link to={tutorHref(s.title,s.focus)}>Explore with AI Tutor</Link></article>)}<Link to="/student/learning?section=resources">Browse the learning resource catalogue</Link></>}
      {view === 'Progress' && <><h3>Learning Milestones</h3><p>{count} of {total} goals completed in this plan.</p>{selected.steps.map((s,i) => <div className="cd-module" key={i}><h3>{s.title}</h3><p>{selected.completedSteps.includes(i) ? 'Completed' : 'Not yet completed'}</p></div>)}</>}
      </div><aside><section className="cd-learning-subjects"><h3>Subject Results</h3><p>Your saved academic results.</p>{profile.data?.subjectAchievements?.slice(0,5).map(subject=><div className="cd-strength" key={subject.subjectName}><span>{subject.subjectName}</span><strong>{subject.markPercentage != null ? `${subject.markPercentage}%` : `Level ${subject.achievementLevel ?? 'unavailable'}`}</strong>{subject.markPercentage != null && <progress value={subject.markPercentage} max={100} aria-label={`${subject.subjectName} saved mark`}/>}</div>)}{!profile.data?.subjectAchievements?.length && <p>Add subject results to track your academic starting point.</p>}<Link to="/student/profile?section=academic">Update results</Link></section><h3>Recommended Learning Resources</h3><p>Use EduRite resources and get help with your current learning objective.</p><div className="cd-learning-resources"><Link to="/student/learning?section=resources"><BookOpen size={22}/> Learning library</Link><Link to={tutorHref(selected.steps[0]?.title || careerName,selected.steps[0]?.focus || '')}><Sparkles size={22}/> AI Tutor</Link><Link to="/student/profile?section=academic"><Target size={22}/> Academic Results</Link></div><h3 className="mt-6">Your Progress</h3><p>{count} completed activities</p><progress value={count} max={total} aria-label="Learning milestone progress"/></aside></div>
    </>}
    {progress.isError && <p role="alert" className="cd-error">Progress was not saved: {progress.error.message}</p>}{progress.isSuccess && <p role="status" className="cd-feedback">Learning progress saved.</p>}
  </section>;
}
