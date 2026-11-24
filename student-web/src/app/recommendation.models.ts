export type RecommendationStatus = 'READY' | 'MISSING' | 'STALE' | 'CV_REQUIRED' | 'EMPTY' | 'NOT_CONFIGURED';

export interface Recommendation {
  internshipId: number;
  title: string;
  companyName: string;
  startDate: string;
  endDate: string;
  technologies: string[];
  score: number;
  explanation: string;
  applicationId: number | null;
  applicationStatus: string | null;
}

export interface RecommendationPage {
  status: RecommendationStatus;
  items: Recommendation[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  generatedAt: string | null;
  cvRevision: number | null;
}
