import { apiClient } from './apiClient';
import type { Career, StudentSubjectAchievement, StudentProfile } from '@/types';
import type { CareerResearchReport, ResearchProgramme } from '@/types/careerResearch';

export type IntelligenceKind = 'ROADMAP' | 'READINESS' | 'COMPARISON' | 'LEARNING' | 'INTERPRETATION';
export type GenerationMode = 'PROFILE' | 'MANUAL';
export interface ManualExplorationInput {
  topic: string; country?: string; educationLevel?: string; knowledgeLevel?: string;
  learningGoal?: string; studyWeeks?: number; curriculum?: string; institution?: string;
  subjects?: {subject:string;mark:number}[];
}
export interface IntelligenceResult {
  title: string; summary: string;
  sections: { title: string; description: string; activities: string[]; duration: string }[];
  skills: string[]; challenges: string[];
}
export interface IntelligenceJob {
  id?: string; kind?: IntelligenceKind; status: 'IDLE' | 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'STALE';
  mode?: GenerationMode; manualInput?: ManualExplorationInput; completedSections?: number[]; saved?:boolean; careerSavedToProfile?:boolean;
  createdAt?: string; updatedAt?: string; error?: string; result?: IntelligenceResult;
  evidence?: { careers: Career[]; programmes: ResearchProgramme[]; requirementsNotice?:string; readinessMetrics?: {programmeId:string;score:number|null;methodology:string;percentagePointGaps:string[]}[] };
}
const base = '/student/career-intelligence';
export const careerIntelligenceService = {
  manualStatus: (kind:IntelligenceKind) => apiClient.get<IntelligenceJob>(base,{params:{kind,mode:'MANUAL'}}).then(r=>r.data),
  generateManual: (kind:IntelligenceKind,manual:ManualExplorationInput,requestKey:string,refresh=false) => apiClient.post<IntelligenceJob>(base,{kind,mode:'MANUAL',manual,requestKey,refresh}).then(r=>r.data),
  progress: (id:string,completedSections:number[]) => apiClient.put<IntelligenceJob>(`${base}/${id}/progress`,{completedSections}).then(r=>r.data),
  save: (id:string) => apiClient.put<IntelligenceJob>(`${base}/${id}/save`).then(r=>r.data),
  saveCareer: (id:string) => apiClient.post<IntelligenceJob>(`${base}/${id}/save-career`).then(r=>r.data),
  importResults: (id:string,expectedResults:StudentSubjectAchievement[]) => apiClient.post<StudentProfile>(`${base}/${id}/import-results`,{confirmed:true,expectedResults}).then(r=>r.data),
  researchHistory: () => apiClient.get<CareerResearchReport[]>('/ai/career-research/history').then(r => r.data),
  status: (kind: IntelligenceKind, careerIds: string[]) => apiClient.get<IntelligenceJob>(base, { params: { kind, ...(careerIds.length ? { careerIds: careerIds.join(',') } : {}) } }).then(r => r.data),
  generate: (kind: IntelligenceKind, careerIds: string[], requestKey: string, refresh = false) => apiClient.post<IntelligenceJob>(base, { kind, careerIds, requestKey, refresh }).then(r => r.data),
  history: () => apiClient.get<IntelligenceJob[]>(`${base}/history`).then(r => Array.isArray(r.data) ? r.data : []),
  favourites: () => apiClient.get<Record<string, boolean>>(`${base}/favourites`).then(r => r.data),
  favourite: (id: string, favourite: boolean) => apiClient.put(`${base}/favourites/${id}`, { favourite }),
};
