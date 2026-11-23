export interface Practice {
  applicationId: number;
  internshipId: number;
  title: string;
  companyName: string;
  studentFirstName: string;
  studentLastName: string;
  indexNumber: string;
  startDate: string;
  endDate: string;
}

export interface PracticeEvaluation {
  feedback: string;
  grade: number | null;
  revision: number;
  updatedAt: string | null;
}

export interface PracticeDetail {
  practice: Practice;
  companyEvaluation: PracticeEvaluation;
  facultyEvaluation: PracticeEvaluation;
  gradeMin: number;
  gradeMax: number;
}

export interface DiaryEntry {
  id: number;
  weekStart: string;
  activities: string;
  revision: number;
  updatedAt: string;
}
