import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, create, type ReactTestRenderer } from 'react-test-renderer';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { StudentProfilePage } from './StudentPages';

const state = vi.hoisted(() => ({
  history: [] as any[], upload: vi.fn(), retry: vi.fn(),
  profile: { id: 'test', firstName: 'Test', lastName: 'Learner', subjectAchievements: [], interests: [], skills: [], qualifications: [], experience: [], profileCompleteness: 0 },
}));
vi.mock('@/hooks/useAuth', () => ({ useAuth: () => ({ user: { id: 'test' }, syncStudentProfileState: vi.fn() }) }));
vi.mock('@/features/subscriptions/access', () => ({
  useSubscriptionAccess: () => ({ data: { entitlements: [] } }),
  PendingPaymentNotice: () => null, AiUsageDisplay: () => null, FeatureLock: () => null,
}));
vi.mock('@/components/student/profile/StudentProfileView', () => ({ StudentProfileView: ({ documentsContent }: any) => documentsContent }));
vi.mock('@/services/apiClient', () => ({ apiClient: { get: async (path: string) => ({ data: path === '/student/transcripts' ? state.history : [] }) } }));
vi.mock('@/services/studentService', () => ({ studentService: {
  getMe: async () => state.profile, listSavedProfiles: async () => [],
  uploadTranscript: (file: File) => state.upload(file), retryTranscriptExtraction: (id: string) => state.retry(id),
} }));
vi.mock('@/services/schoolService', () => ({ schoolService: { getMySchoolStatus: async () => ({ status: 'NONE' }) } }));
let tree: ReactTestRenderer;
afterEach(() => { tree?.unmount(); vi.clearAllMocks(); });
const flush = async () => { await act(async () => { await new Promise(resolve => setTimeout(resolve, 30)); }); };
const statuses = () => tree.root.findAllByProps({ role: 'status' }).map(node => node.children.join(''));
describe('transcript current status', () => {
  it('replaces processing with failure, then replaces failure with the retry outcome', async () => {
    state.history = [];
    let finishUpload!: () => void;
    state.upload.mockImplementation(() => new Promise(resolve => { finishUpload = () => {
      state.history = [{ documentId: 'certificate.pdf', extraction: { status: 'RETRY_REQUIRED', message: 'OCR failed. Saved marks were not changed.', errorCode: 'TEST_FAILURE', subjects: [] } }];
      resolve(state.profile);
    }; }));
    const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
    await act(async () => { tree = create(<QueryClientProvider client={client}><MemoryRouter><StudentProfilePage /></MemoryRouter></QueryClientProvider>); });
    await flush();
    const inputs = tree.root.findAllByProps({ type: 'file' });
    await act(async () => { inputs[1].props.onChange({ target: { files: [{ name: 'Certificate_A4_Fixed.pdf' }] }, currentTarget: { value: '' } }); });
    await flush();
    expect(statuses()).toEqual(['Uploading transcript and extracting academic results...']);
    await act(async () => { finishUpload(); }); await flush(); await flush();
    expect(statuses()).toEqual(['OCR failed. Saved marks were not changed.']);
    state.retry.mockImplementation(async () => {
      state.history = [{ documentId: 'certificate.pdf', extraction: { status: 'REVIEW_REQUIRED', message: 'Review extracted results. Saved marks have not changed.', subjects: [] } }];
      return state.profile;
    });
    const retry = tree.root.findAllByType('button').find(button => button.children.join('') === 'Retry extraction');
    await act(async () => { retry!.props.onClick(); }); await flush(); await flush();
    expect(statuses()).toEqual(['Review extracted results. Saved marks have not changed.']);
    expect(JSON.stringify(tree.toJSON())).not.toContain('Processing academic result extraction');
    expect(JSON.stringify(tree.toJSON())).not.toContain('TEST_FAILURE');
    client.clear();
  });
});
