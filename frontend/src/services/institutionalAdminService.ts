import type { InstitutionalInfo, UpdateInstitutionalInfoPayload } from '../types/institutional';
import { apiRequest } from './apiClient';

function trimToNull(value?: string | null): string | null {
  if (!value) {
    return null;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function getPillarDescription(info: InstitutionalInfo, index: string, fallbackPosition: number): string {
  const byIndex = info.pillars.find((pillar) => pillar.index === index);
  const target = byIndex ?? info.pillars[fallbackPosition];
  return (target?.description ?? '').trim();
}

export function toUpdateInstitutionalPayload(info: InstitutionalInfo): UpdateInstitutionalInfoPayload {
  return {
    heroEyebrow: info.heroEyebrow.trim(),
    heroDescription: info.heroDescription.trim(),
    quoteText: trimToNull(info.quoteText),
    quoteAuthor: trimToNull(info.quoteAuthor),
    aboutSummary: info.aboutSummary.trim(),
    partner: {
      name: info.partner.name.trim(),
      description: info.partner.description.trim(),
      url: info.partner.url.trim(),
    },
    teachingDescription: getPillarDescription(info, '01', 0),
    researchDescription: getPillarDescription(info, '02', 1),
    extensionDescription: getPillarDescription(info, '03', 2),
    mission: info.mission.trim(),
    vision: info.vision.trim(),
    values: info.values.trim(),
    objectives: info.objectives.trim(),
    footerSummary: info.footerSummary.trim(),
    contact: {
      email: info.contact.email.trim(),
      instagramHandle: info.contact.instagramHandle.trim(),
      instagramUrl: info.contact.instagramUrl.trim(),
    },
  };
}

export const institutionalAdminService = {
  async getInstitutionalInfo(signal?: AbortSignal): Promise<InstitutionalInfo> {
    return apiRequest<InstitutionalInfo>('/api/admin/institutional', {
      method: 'GET',
      signal,
    });
  },

  async updateInstitutionalInfo(info: InstitutionalInfo): Promise<InstitutionalInfo> {
    return apiRequest<InstitutionalInfo>('/api/admin/institutional', {
      method: 'PUT',
      body: toUpdateInstitutionalPayload(info),
    });
  },
};
