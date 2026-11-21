export type ApplicationStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED';

export interface StudentInternship {
  id: number;
  companyId: number;
  companyName: string;
  title: string;
  description: string;
  requirements: string;
  startDate: string;
  endDate: string;
  technologies: string[];
  available: boolean;
  applicationId: number | null;
  applicationStatus: ApplicationStatus | null;
}

export interface StudentApplication {
  id: number;
  internship: StudentInternship;
  status: ApplicationStatus;
  appliedAt: string;
  decidedAt: string | null;
}

export interface ResultPage<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface InternshipFilters {
  companies: { id: number; name: string }[];
  technologies: { id: number; name: string }[];
}
