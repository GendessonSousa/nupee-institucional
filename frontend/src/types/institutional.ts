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
 * Contrato tipado das informações institucionais públicas exibidas nas seções da landing page.
 */
export interface InstitutionalInfo {
  heroEyebrow: string;
  heroDescription: string;
  quoteText?: string;
  quoteAuthor?: string;
  aboutSummary: string;
  partner: InstitutionalPartner;
  pillars: PillarItem[];
  mission: string;
  vision: string;
  values: string;
  objectives: string;
  footerSummary: string;
  contact: InstitutionalContact;
}
