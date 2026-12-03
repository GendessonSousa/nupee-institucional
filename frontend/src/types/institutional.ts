export interface PillarItem {
  index: string;
  title: string;
  description: string;
}

export interface InstitutionalPartner {
  name: string;
  description: string;
  url: string;
}

export interface InstitutionalContact {
  email: string;
  instagramHandle: string;
  instagramUrl: string;
}

/**
 * Contrato tipado das informações institucionais públicas e administrativas.
 */
export interface InstitutionalInfo {
  heroEyebrow: string;
  heroDescription: string;
  quoteText?: string | null;
  quoteAuthor?: string | null;
  aboutSummary: string;
  partner: InstitutionalPartner;
  pillars: PillarItem[];
  mission: string;
  vision: string;
  values: string;
  objectives: string;
  footerSummary: string;
  contact: InstitutionalContact;
  updatedAt?: string;
}

/**
 * Payload esperado por PUT /api/admin/institutional no backend.
 */
export interface UpdateInstitutionalInfoPayload {
  heroEyebrow: string;
  heroDescription: string;
  quoteText: string | null;
  quoteAuthor: string | null;
  aboutSummary: string;
  partner: InstitutionalPartner;
  teachingDescription: string;
  researchDescription: string;
  extensionDescription: string;
  mission: string;
  vision: string;
  values: string;
  objectives: string;
  footerSummary: string;
  contact: InstitutionalContact;
}
