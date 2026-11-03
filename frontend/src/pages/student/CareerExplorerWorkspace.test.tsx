import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, create, type ReactTestRenderer } from 'react-test-renderer';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { CareerDevelopmentWorkspace } from '@/components/student/career/CareerDevelopmentWorkspace';
import { studentSections } from '@/components/student/StudentSectionNavigation';

const state=vi.hoisted(() => ({remaining:10, generation:vi.fn(), save:vi.fn(), remove:vi.fn(), select:vi.fn(), favourite:vi.fn(), generateResearch:vi.fn(), report:undefined as any, researchPending:false, researchError:undefined as string|undefined,
  list:vi.fn(),job:{status:'IDLE'} as any, saved:['a','b'], selected:'Civil Engineer', profile:{selectedGrade:'Grade 11',interests:['Engineering'],skills:['Design'],subjectAchievements:[]} as any}));
const careers=[{id:'a',title:'Civil Engineer',industry:'Engineering',description:'Plan infrastructure.'},{id:'b',title:'Data Analyst',industry:'Technology',description:'Analyse data.'}];
vi.mock('@/hooks/useAuth',()=>({useAuth:()=>({user:{id:'student-a'}})}));
vi.mock('@/features/subscriptions/access',()=>({AccessBadge:()=>null,RequireEntitlement:({children}:any)=>children,useSubscriptionAccess:()=>({data:{accessAllowed:true,aiUsage:{remaining:state.remaining},entitlements:['CAREER_ROADMAP_ADVANCED','PERSONALISED_CAREER_RECOMMENDATIONS','ACADEMIC_ANALYSIS','CAREER_ROADMAP_PERSONALISED']}})}));
vi.mock('@/services/studentService',()=>({studentService:{getMe:async()=>state.profile,savedCareers:async()=>state.saved,saveCareer:async(id:string)=>state.save(id),unsaveCareer:async(id:string)=>state.remove(id)}}));
vi.mock('@/services/careerService',()=>({careerService:{list:async(params:any)=>{state.list(params);return {content:careers,totalPages:1};},details:async(id:string)=>careers.find(c=>c.id===id)}}));
vi.mock('@/services/recommendationService',()=>({recommendationService:{mine:async()=>({inputsUsed:['Saved interests']})}}));
vi.mock('@/services/featureModulesService',()=>({featureModulesService:{selectedCareer:async()=>({careerName:state.selected}),selectCareer:async(name:string)=>{state.select(name);return {careerName:name};}}}));
vi.mock('@/services/careerIntelligenceService',()=>({careerIntelligenceService:{researchHistory:async()=>[],status:async()=>state.job,generate:async(...args:unknown[])=>{state.generation(...args);return {status:'RUNNING'};},history:async()=>[],favourites:async()=>({a:true}),favourite:async(...args:unknown[])=>state.favourite(...args)}}));
vi.mock('@/components/student/guidance/useCareerGuidance',()=>({hasGuidanceEvidence:(p:any)=>Boolean(p?.interests?.length),useCareerGuidance:()=>({result:state.report?{report:state.report}:undefined,generate:state.generateResearch,isPending:state.researchPending,error:state.researchError,retry:vi.fn()})}));
vi.mock('@/services/studyPlanService',()=>({studyPlanService:{history:async()=>[],generate:vi.fn(),progress:vi.fn()}}));
vi.mock('@/components/student/explore/ExploreDirectory',()=>({ExploreCourses:()=> <div>Course directory</div>,ExploreInstitutions:()=> <div>Institution directory</div>}));
vi.mock('@/components/student/career/ExploreResources',()=>({ExploreOpportunities:({fundingOnly}:any)=> <div>{fundingOnly?'Bursary directory':'Opportunity directory'}</div>}));
vi.mock('./StudentPages',()=>({StudentPsychometricPage:()=> <div>Assessment questions and history</div>}));

let renderer:ReactTestRenderer;
let client:QueryClient;
const flush=async()=>{await act(async()=>{await new Promise(r=>setTimeout(r,20));});};
async function mount(path='/student/career-explorer?section=matches') {
  client=new QueryClient({defaultOptions:{queries:{retry:false},mutations:{retry:false}}});
  await act(async()=>{renderer=create(<QueryClientProvider client={client}><MemoryRouter initialEntries={[path]}><CareerDevelopmentWorkspace/></MemoryRouter></QueryClientProvider>);});
  await flush();
}
const text=()=>JSON.stringify(renderer.toJSON());
const button=(label:string)=>renderer.root.findAllByType('button').find(b=>JSON.stringify(b.children.filter(c=>typeof c==='string')).includes(label))!;
const click=async(label:string)=>{await act(async()=>button(label).props.onClick());await flush();};
beforeEach(()=>{state.remaining=10;state.report=undefined;state.researchPending=false;state.researchError=undefined;state.job={status:'IDLE'};state.saved=['a','b'];state.selected='Civil Engineer';vi.clearAllMocks();});
afterEach(()=>{if(renderer) act(()=>renderer.unmount());client?.clear();});

describe('six-page Career Explorer',()=>{
  it('has exactly the six reference destinations and removes Career Guidance from the explorer',()=>{
    const group=studentSections.find(g=>g.label==='Career Explorer')!;
    expect(group.links.map(([label])=>label)).toEqual(['Discover','Career Match','Career Path','Learning Path','Academic Readiness','Saved Careers']);
  });
  it.each([['discover','Explore. Discover.'],['career-path','Generate My Career Roadmap'],['learning-path','Generate My Learning Plan'],['readiness','Assess My Academic Readiness'],['saved','My Saved Careers']])('renders %s without generating on mount',async(section,title)=>{
    await mount(`/student/career-explorer?section=${section}`);
    expect(text()).toContain(title);expect(state.generation).not.toHaveBeenCalled();expect(state.generateResearch).not.toHaveBeenCalled();
  });
  it('starts career matching only through the explicit action',async()=>{
    await mount();expect(text()).not.toContain('Your Career Match Results');await click('Generate My Career Matches');expect(state.generateResearch).toHaveBeenCalledOnce();
  });
  it('disables generation when the backend allowance is exhausted',async()=>{
    state.remaining=0;await mount();expect(button('Generate My Career Matches').props.disabled).toBe(true);
  });
  it('shows an honest loading state and blocks duplicate generation',async()=>{
    state.researchPending=true;await mount();expect(button('Generating').props.disabled).toBe(true);expect(text()).toContain('Preparing your personalised recommendations');
  });
  it('sets the selected goal through the shared backend selection',async()=>{
    await mount('/student/career-explorer?section=discover');await click('Set goal');expect(state.select).toHaveBeenCalledWith('Civil Engineer');expect(text()).toContain('Career goal saved');
  });
  it('saves catalogue careers without using AI',async()=>{
    state.saved=[];await mount('/student/career-explorer?section=discover');const b=renderer.root.findAllByType('button').find(b=>b.props['aria-label']==='Save Civil Engineer')!;
    await act(async()=>b.props.onClick());await flush();expect(state.save).toHaveBeenCalledWith('a');expect(state.generation).not.toHaveBeenCalled();
  });
  it('searches across the category directories',async()=>{
    await mount('/student/career-explorer?section=discover');await click('Courses');expect(text()).toContain('Course directory');await click('Institutions');expect(text()).toContain('Institution directory');await click('Bursaries');expect(text()).toContain('Bursary directory');await click('Opportunities');expect(text()).toContain('Opportunity directory');
  });
  it('compares only after two careers are checked and never invokes AI to list saved careers',async()=>{
    await mount('/student/career-explorer?section=saved');expect(button('Compare Selected Careers With AI').props.disabled).toBe(true);
    const boxes=renderer.root.findAllByType('input').filter(i=>i.props.type==='checkbox');
    await act(async()=>boxes[0].props.onChange({target:{checked:true}}));
    await act(async()=>renderer.root.findAllByType('input').filter(i=>i.props.type==='checkbox')[1].props.onChange({target:{checked:true}}));
    await flush();await click('Compare Selected Careers With AI');expect(state.generation).toHaveBeenCalledWith('COMPARISON',['a','b'],expect.any(String),false);expect(state.generateResearch).not.toHaveBeenCalled();
  });
  it('persists favorites without an AI request',async()=>{
    await mount('/student/career-explorer?section=saved');const b=renderer.root.findAllByType('button').find(b=>b.props['aria-label']==='Favorite Civil Engineer')!;
    await act(async()=>b.props.onClick());await flush();expect(state.favourite).toHaveBeenCalledWith('a',false);expect(state.generation).not.toHaveBeenCalled();
  });
  it('filters the full backend catalogue by industry and resets pagination',async()=>{
    await mount('/student/career-explorer?section=discover');
    const select=renderer.root.findAllByType('select').find(s=>s.props['aria-label']==='Filter by industry')!;
    await act(async()=>select.props.onChange({target:{value:'Engineering'}}));await flush();
    expect(state.list).toHaveBeenLastCalledWith({q:'',industry:'Engineering',page:0,size:20});
    await click('View all');
    expect(renderer.root.findAllByType('select').find(s=>s.props['aria-label']==='Filter by industry')!.props.value).toBe('');
  });
  it('opens the previewed career path rather than the previously selected goal',async()=>{
    await mount('/student/career-explorer?section=discover');
    const details=renderer.root.findAllByType('button').filter(b=>b.children.includes('View details'));
    await act(async()=>details[1].props.onClick());
    const path=renderer.root.findAllByType('a').find(a=>a.children.includes('Open Career Path'))!;
    expect(path.props.href).toContain('career=Data%20Analyst');
  });
  it('does not reuse the discovery search to hide saved careers',async()=>{
    await mount('/student/career-explorer?section=saved&q=unrelated');
    expect(text()).toContain('Civil Engineer');expect(text()).toContain('Data Analyst');
    const search=renderer.root.findAllByType('input').find(i=>i.props['aria-label']==='Search saved careers')!;
    await act(async()=>search.props.onChange({target:{value:'missing career'}}));
    expect(text()).toContain('No saved careers match');
    await click('Show all saved careers');expect(text()).toContain('Data Analyst');
  });
  it('keeps checked careers selected if removal fails',async()=>{
    state.remove.mockRejectedValueOnce(new Error('Please retry removal'));
    await mount('/student/career-explorer?section=saved');
    const checkbox=renderer.root.findAllByType('input').find(i=>i.props['aria-label']==='Compare Civil Engineer')!;
    await act(async()=>checkbox.props.onChange({target:{checked:true}}));
    await click('Remove');
    expect(renderer.root.findAllByType('input').find(i=>i.props['aria-label']==='Compare Civil Engineer')!.props.checked).toBe(true);
    expect(text()).toContain('Please retry removal');
  });
  it('shows a stale generation notice after relevant evidence changes',async()=>{state.job={status:'STALE'};await mount('/student/career-explorer?section=career-path');expect(text()).toContain('programme evidence changed');});
  it('renders persisted roadmaps as expandable timeline stages',async()=>{
    state.job={status:'SUCCEEDED',evidence:{careers:careers.slice(0,1),programmes:[]},result:{title:'Your roadmap',summary:'Based on your saved grade.',sections:[{title:'Complete school',description:'Continue your subjects.',activities:['Review your results'],duration:'Varies'}],skills:['Design'],challenges:['Verify programme requirements']}};
    await mount('/student/career-explorer?section=career-path');expect(text()).toContain('Complete school');expect(renderer.root.findAllByType('details').length).toBeGreaterThan(0);expect(state.generation).not.toHaveBeenCalled();
  });
});
