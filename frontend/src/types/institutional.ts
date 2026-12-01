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

/**
 * Contrato tipado das informações institucionais exibidas nas seções da Issue #6
 * (Hero, Sobre/Parceiro e Pilares). Será estendido nas próximas issues conforme novas seções.
 */
export interface InstitutionalInfo {
  heroEyebrow: string;
  heroDescription: string;
  quoteText?: string;
  quoteAuthor?: string;
  aboutSummary: string;
  partner: InstitutionalPartner;
  pillars: PillarItem[];
}
