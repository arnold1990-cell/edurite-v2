import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, create, type ReactTestRenderer } from 'react-test-renderer';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { StudentProfilePage } from './StudentPages';

const state = vi.hoisted(() => ({
  history: [] as any[], upload: vi.fn(), retry: vi.fn(), update: vi.fn(),
  profile: { id: 'test', firstName: 'Test', lastName: 'Learner', subjectAchievements: [] as any[], interests: [], skills: [], qualifications: [], experience: [], profileCompleteness: 0 },
}));
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'test' }, syncStudentProfileState: vi.fn() }) }));
vi.mock('@/features/subscriptions/access', () => ({
  useSubscriptionAccess: () => ({ data: { entitlements: [] } }),
  PendingPaymentNotice: () => null, AiUsageDisplay: () => null, FeatureLock: () => null,
}));
vi.mock('@/components/student/profile/StudentProfileView', () => ({ StudentProfileView: ({ academicContent, onSave, saveError }: any) => <>{academicContent}<button onClick={onSave}>Save test profile</button>{saveError && <p role="alert">{saveError}</p>}</> }));
vi.mock('@/services/apiClient', () => ({ apiClient: { get: async (path: string) => ({ data: path === '/student/transcripts' ? state.history : [] }) } }));
vi.mock('@/services/studentService', () => ({ studentService: {
  getMe: async () => state.profile, updateMe: (payload: any) => state.update(payload), listSavedProfiles: async () => [],
  uploadTranscript: (file: File) => state.upload(file), retryTranscriptExtraction: (id: string) => state.retry(id),
} }));
vi.mock('@/services/gamificationService', () => ({ gamificationService: { completeTask: async () => ({}) } }));
vi.mock('@/services/schoolService', () => ({ schoolService: { getMySchoolStatus: async () => ({ status: 'NONE' }) } }));
let tree: ReactTestRenderer;
afterEach(() => { tree?.unmount(); vi.clearAllMocks(); });
const flush = async () => { await act(async () => { await new Promise(resolve => setTimeout(resolve, 30)); }); };
const statuses = () => tree.root.findAllByProps({ role: 'status' }).map(node => node.children.join(''));
describe('manual academic route without OCR', () => {
  it('saves letter grades with curriculum and restores them after remount despite failed extraction', async () => {
    state.history = [{ documentId: 'failed.pdf', extraction: { status: 'RETRY_REQUIRED', message: 'OCR unavailable', subjects: [] } }];
    state.profile.subjectAchievements = [];
    state.update.mockImplementation(async payload => {
      state.profile = { ...state.profile, ...payload };
      return state.profile;
    });
    const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
    const mount = async () => {
      await act(async () => { tree = create(<QueryClientProvider client={client}><MemoryRouter><StudentProfilePage /></MemoryRouter></QueryClientProvider>); });
      await flush();
    };
    await mount();
    await act(async () => tree.root.findAllByType('select').find(node => node.props['aria-label'] === 'Achievement level')!.props.onChange({ target: { value: '6' } }));
    const curriculum = tree.root.findAllByType('input').find(node => node.props.list === 'academic-curricula')!;
    await act(async () => curriculum.props.onChange({ target: { value: 'IGCSE' } }));
    expect(tree.root.findAllByType('select').find(node => node.props['aria-label'] === 'Achievement level')!.props.value).toBe(6);
    await act(async () => tree.root.findAllByType('input').find(node => node.props['aria-label'] === 'Subject as printed on report')!.props.onChange({ target: { value: 'Physics' } }));
    await act(async () => tree.root.findAllByType('input').find(node => node.props['aria-label'] === 'Letter grade')!.props.onChange({ target: { value: 'A*' } }));
    await act(async () => tree.root.findAllByType('button').find(node => node.children.join('') === 'Save test profile')!.props.onClick());
    await flush();
    expect(state.update).toHaveBeenCalledTimes(1);
    expect(state.update.mock.calls[0][0].subjectAchievements).toEqual([expect.objectContaining({ subjectName: 'Physics', curriculum: 'IGCSE', letterGrade: 'A*', markPercentage: null, achievementLevel: null })]);
    expect(state.upload).not.toHaveBeenCalled();
    await act(async () => tree.unmount()); client.clear();
    await mount();
    expect(tree.root.findAllByType('input').find(node => node.props['aria-label'] === 'Letter grade')!.props.value).toBe('A*');
    expect(JSON.stringify(tree.toJSON())).toContain('Grade A*');
    client.clear();
  });
});
